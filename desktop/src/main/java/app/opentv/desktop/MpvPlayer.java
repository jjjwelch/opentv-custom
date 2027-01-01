/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop;

import com.sun.jna.Callback;
import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;
import java.io.File;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * libmpv, drawing each frame into memory so that the app can put anything it likes on top.
 *
 * mpv can also own a window and draw into that faster, but then nothing can be drawn over it on
 * Windows.
 */
public final class MpvPlayer implements AutoCloseable {
    /**
         * Called on the render thread. The pixels stay as they are until {@link #BUFFERS} - 1 more
         * frames have come, and for as long as the pointer is kept if the size changes.
         */
    public interface FrameSink {
        void onFrame(Pointer pixels, int width, int height, int stride);
    }

    /** Called on mpv's event thread. */
    public interface Events {
        /** mpv has begun on a new address; what it says from here on is about that one. */
        void onStart();
        /** There is a picture, or there is one again after a jump. */
        void onPlaying();
        void onEnd(int reason, int error, String text);
        void onLog(String line);
    }

    public static final int END_FINISHED = 0;
    public static final int END_ERROR = 4;
    public static final int ERROR_LOADING = -13;
    public static final int ERROR_NOTHING = -16;
    public static final int ERROR_FORMAT = -17;

    interface Mpv extends Library {
        Pointer mpv_create();
        int mpv_initialize(Pointer ctx);
        void mpv_terminate_destroy(Pointer ctx);
        int mpv_set_option_string(Pointer ctx, String name, String value);
        int mpv_set_property_string(Pointer ctx, String name, String value);
        Pointer mpv_get_property_string(Pointer ctx, String name);
        int mpv_command(Pointer ctx, String[] args);
        int mpv_request_log_messages(Pointer ctx, String level);
        Pointer mpv_wait_event(Pointer ctx, double timeout);
        void mpv_wakeup(Pointer ctx);
        void mpv_free(Pointer data);
        String mpv_error_string(int error);
        int mpv_render_context_create(PointerByReference out, Pointer ctx, Pointer params);
        void mpv_render_context_set_update_callback(Pointer render, UpdateCallback callback, Pointer data);
        long mpv_render_context_update(Pointer render);
        int mpv_render_context_render(Pointer render, Pointer params);
        void mpv_render_context_free(Pointer render);
    }

    interface UpdateCallback extends Callback {
        void invoke(Pointer data);
    }

    interface CLib extends Library {
        Pointer setlocale(int category, String locale);
    }

    /**
     * Frames kept apart. The window draws a frame from where mpv put it, so mpv must be writing the
     * next ones somewhere else: sharing one place tore the picture and cut pieces off the subtitles.
     */
    static final int BUFFERS = 6;

    private static final int EVENT_SHUTDOWN = 1;
    private static final int EVENT_LOG_MESSAGE = 2;
    private static final int EVENT_START_FILE = 6;
    private static final int EVENT_END_FILE = 7;
    private static final int EVENT_VIDEO_RECONFIG = 17;
    private static final int EVENT_PLAYBACK_RESTART = 21;
    private static final int PARAM_API_TYPE = 1;
    private static final int PARAM_SW_SIZE = 17;
    private static final int PARAM_SW_FORMAT = 18;
    private static final int PARAM_SW_STRIDE = 19;
    private static final int PARAM_SW_POINTER = 20;

    private final Mpv mpv;
    private final Pointer ctx;
    private final Pointer render;
    private final FrameSink frames;
    private final Events events;
    /** Held for reading while mpv is in use, and for writing to take it away. */
    private final ReentrantReadWriteLock use = new ReentrantReadWriteLock();
    private final Semaphore wake = new Semaphore(0);
    // Kept in a field: JNA would otherwise let it be collected while mpv still calls it.
    private final UpdateCallback onUpdate = data -> wake.release();
    private final Thread renderThread;
    private final Thread eventThread;
    private volatile boolean running = true;
    private volatile boolean closed;
    private volatile int targetWidth = 1280;
    private volatile int targetHeight = 720;
    private volatile int videoWidth;
    private volatile int videoHeight;

    public MpvPlayer(Map<String, String> options, FrameSink frames, Events events) {
        this.frames = frames;
        this.events = events;
        mpv = load();
        // mpv refuses to start unless numbers are written with a dot, whatever the system's language.
        if (!Platform.isWindows()) Native.load("c", CLib.class).setlocale(1, "C");
        ctx = mpv.mpv_create();
        if (ctx == null) throw new IllegalStateException("mpv could not start");
        option("vo", "libmpv");
        option("config", "no");
        option("terminal", "no");
        option("ytdl", "no");
        option("load-scripts", "no");
        option("input-default-bindings", "no");
        option("idle", "yes");
        // The graphics chip decodes where it can, then hands the picture back to be drawn here.
        option("hwdec", "auto-copy-safe");
        option("network-timeout", "15");
        option("demuxer-max-bytes", "64MiB");
        options.forEach(this::option);
        check(mpv.mpv_initialize(ctx), "start mpv");
        mpv.mpv_request_log_messages(ctx, "warn");

        Memory api = cString("sw");
        Memory params = params(new int[] {PARAM_API_TYPE}, new Pointer[] {api});
        PointerByReference out = new PointerByReference();
        check(mpv.mpv_render_context_create(out, ctx, params), "set up drawing");
        render = out.getValue();
        mpv.mpv_render_context_set_update_callback(render, onUpdate, null);

        renderThread = new Thread(this::renderLoop, "mpv-render");
        eventThread = new Thread(this::eventLoop, "mpv-events");
        renderThread.setDaemon(true);
        eventThread.setDaemon(true);
        renderThread.start();
        eventThread.start();
    }

    private static Mpv load() {
        String bundled = System.getProperty("compose.application.resources.dir");
        if (Platform.isWindows()) {
            File dll = bundled == null ? null : new File(bundled, "libmpv-2.dll");
            return Native.load(dll != null && dll.isFile() ? dll.getAbsolutePath() : "libmpv-2", Mpv.class);
        }
        UnsatisfiedLinkError last = null;
        for (String name : new String[] {"libmpv.so.2", "libmpv.so.1", "mpv"}) {
            try {
                return Native.load(name, Mpv.class);
            } catch (UnsatisfiedLinkError e) {
                last = e;
            }
        }
        throw last;
    }

    private void option(String name, String value) {
        int result = mpv.mpv_set_option_string(ctx, name, value);
        if (result < 0) events.onLog("mpv option " + name + ": " + mpv.mpv_error_string(result));
    }

    private void check(int result, String doing) {
        if (result < 0) throw new IllegalStateException("Could not " + doing + ": " + mpv.mpv_error_string(result));
    }

    /** Runs one of mpv's commands, such as "loadfile" and an address. */
    public void command(String... words) {
        String[] args = Arrays.copyOf(words, words.length + 1);
        use.readLock().lock();
        try {
            if (closed) return;
            int result = mpv.mpv_command(ctx, args);
            if (result < 0) events.onLog("mpv " + words[0] + ": " + mpv.mpv_error_string(result));
        } finally {
            use.readLock().unlock();
        }
    }

    public void set(String property, String value) {
        use.readLock().lock();
        try {
            if (!closed) mpv.mpv_set_property_string(ctx, property, value);
        } finally {
            use.readLock().unlock();
        }
    }

    /** A property as text, or null when mpv has no value for it yet. */
    public String get(String property) {
        use.readLock().lock();
        try {
            if (closed) return null;
            Pointer value = mpv.mpv_get_property_string(ctx, property);
            if (value == null) return null;
            try {
                return value.getString(0, "UTF-8");
            } finally {
                mpv.mpv_free(value);
            }
        } finally {
            use.readLock().unlock();
        }
    }

    /** The size of the area the picture is shown in. Frames are never drawn larger than the video itself. */
    public void setTargetSize(int width, int height) {
        targetWidth = Math.max(16, width);
        targetHeight = Math.max(16, height);
    }

    private void renderLoop() {
        Memory size = new Memory(8);
        Memory stride = new Memory(Native.SIZE_T_SIZE);
        Memory format = cString("bgr0");
        Pointer[] buffers = null;
        int next = 0;
        int width = 0;
        int height = 0;
        while (running) {
            try {
                if (!wake.tryAcquire(500, TimeUnit.MILLISECONDS)) continue;
            } catch (InterruptedException e) {
                return;
            }
            wake.drainPermits();
            if (!running || (mpv.mpv_render_context_update(render) & 1) == 0) continue;

            int[] wanted = frameSize();
            if (wanted == null) continue;
            if (buffers == null || wanted[0] != width || wanted[1] != height) {
                width = wanted[0];
                height = wanted[1];
                // mpv is quickest with rows and start address on 64-byte boundaries.
                buffers = new Pointer[BUFFERS];
                for (int i = 0; i < BUFFERS; i++) {
                    Memory block = new Memory((long) strideOf(width) * height + 64);
                    buffers[i] = block.share((64 - Pointer.nativeValue(block) % 64) % 64);
                }
            }
            Pointer pixels = buffers[next];
            next = (next + 1) % BUFFERS;
            int rowBytes = strideOf(width);
            size.setInt(0, width);
            size.setInt(4, height);
            if (Native.SIZE_T_SIZE == 8) stride.setLong(0, rowBytes);
            else stride.setInt(0, rowBytes);
            Memory params = params(
                new int[] {PARAM_SW_SIZE, PARAM_SW_FORMAT, PARAM_SW_STRIDE, PARAM_SW_POINTER},
                new Pointer[] {size, format, stride, pixels});
            int result = mpv.mpv_render_context_render(render, params);
            if (result < 0) {
                events.onLog("Drawing failed: " + mpv.mpv_error_string(result));
                continue;
            }
            frames.onFrame(pixels, width, height, rowBytes);
        }
        mpv.mpv_render_context_set_update_callback(render, null, null);
        mpv.mpv_render_context_free(render);
    }

    /** The video's own shape and size, or smaller if the window is. */
    private int[] frameSize() {
        int width = videoWidth;
        int height = videoHeight;
        if (width <= 0 || height <= 0) return null;
        double scale = Math.min(1.0, Math.min(targetWidth / (double) width, targetHeight / (double) height));
        return new int[] {Math.max(2, (int) Math.round(width * scale)), Math.max(2, (int) Math.round(height * scale))};
    }

    private static int number(String value) {
        try {
            return value == null ? 0 : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int strideOf(int width) {
        return (width * 4 + 63) / 64 * 64;
    }

    private void eventLoop() {
        while (running) {
            Pointer event = mpv.mpv_wait_event(ctx, 1.0);
            int id = event.getInt(0);
            // struct mpv_event { int event_id; int error; uint64_t reply_userdata; void *data; }
            Pointer data = event.getPointer(16);
            if (id == EVENT_SHUTDOWN) return;
            if (id == EVENT_START_FILE) events.onStart();
            if (id == EVENT_PLAYBACK_RESTART) events.onPlaying();
            if (id == EVENT_VIDEO_RECONFIG) {
                // Kept for the drawing thread, which must never wait for mpv.
                videoWidth = number(get("dwidth"));
                videoHeight = number(get("dheight"));
                wake.release();
            }
            if (id == EVENT_LOG_MESSAGE && data != null) {
                // struct { const char *prefix, *level, *text; … }
                events.onLog("mpv " + text(data, 0) + ": " + text(data, 2).strip());
            }
            if (id == EVENT_END_FILE && data != null) {
                // struct { int reason; int error; … }
                int error = data.getInt(4);
                events.onEnd(data.getInt(0), error, error < 0 ? mpv.mpv_error_string(error) : "");
            }
        }
    }

    private static String text(Pointer struct, int index) {
        Pointer p = struct.getPointer((long) index * Native.POINTER_SIZE);
        return p == null ? "" : p.getString(0, "UTF-8");
    }

    private static Memory cString(String value) {
        Memory memory = new Memory(value.length() + 1L);
        memory.setString(0, value);
        return memory;
    }

    /** An mpv_render_param array, ended by an all-zero entry. Keeps its values reachable through the caller. */
    private static Memory params(int[] types, Pointer[] values) {
        Memory memory = new Memory(16L * (types.length + 1));
        memory.clear();
        for (int i = 0; i < types.length; i++) {
            memory.setInt(16L * i, types[i]);
            memory.setPointer(16L * i + 8, values[i]);
        }
        return memory;
    }

    @Override
    public void close() {
        if (!running) return;
        running = false;
        wake.release();
        mpv.mpv_wakeup(ctx);
        try {
            // Drawing has to be finished with before mpv itself goes.
            renderThread.join(3000);
            eventThread.join(3000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        use.writeLock().lock();
        try {
            closed = true;
            if (!renderThread.isAlive() && !eventThread.isAlive()) mpv.mpv_terminate_destroy(ctx);
        } finally {
            use.writeLock().unlock();
        }
    }
}
