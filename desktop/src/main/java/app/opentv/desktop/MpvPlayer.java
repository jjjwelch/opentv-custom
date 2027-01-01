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
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * libmpv, drawing each frame into memory so that the app can put anything it likes on top.
 *
 * mpv can also own a window and draw into that faster, but then nothing can be drawn over it on
 * Windows. Whether this route is quick enough is the question the test app is here to answer.
 */
public final class MpvPlayer implements AutoCloseable {
    /** Called on the render thread. The pixels are only valid until it returns. */
    public interface FrameSink {
        void onFrame(Pointer pixels, int width, int height, int stride);
    }

    public interface StatusSink {
        void onStatus(String line);
    }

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

    private static final int EVENT_SHUTDOWN = 1;
    private static final int EVENT_LOG_MESSAGE = 2;
    private static final int EVENT_START_FILE = 6;
    private static final int EVENT_END_FILE = 7;
    private static final int EVENT_FILE_LOADED = 8;
    private static final int PARAM_API_TYPE = 1;
    private static final int PARAM_SW_SIZE = 17;
    private static final int PARAM_SW_FORMAT = 18;
    private static final int PARAM_SW_STRIDE = 19;
    private static final int PARAM_SW_POINTER = 20;

    private final Mpv mpv;
    private final Pointer ctx;
    private final Pointer render;
    private final FrameSink frames;
    private final StatusSink status;
    private final StatusSink log;
    private final Semaphore wake = new Semaphore(0);
    // Kept in a field: JNA would otherwise let it be collected while mpv still calls it.
    private final UpdateCallback onUpdate = data -> wake.release();
    private final Thread renderThread;
    private final Thread eventThread;
    private volatile boolean running = true;
    private volatile boolean closed;
    private volatile int targetWidth = 1280;
    private volatile int targetHeight = 720;
    private volatile long longestGapNanos;
    private volatile long rendered;

    public MpvPlayer(Map<String, String> options, FrameSink frames, StatusSink status, StatusSink log) {
        this.frames = frames;
        this.log = log;
        this.status = status;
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
        if (result < 0) status.onStatus("mpv option " + name + ": " + mpv.mpv_error_string(result));
    }

    private void check(int result, String doing) {
        if (result < 0) throw new IllegalStateException("Could not " + doing + ": " + mpv.mpv_error_string(result));
    }

    public synchronized void play(String url) {
        if (closed) return;
        int result = mpv.mpv_command(ctx, new String[] {"loadfile", url, null});
        if (result < 0) status.onStatus("Could not open the channel: " + mpv.mpv_error_string(result));
    }

    public synchronized void set(String property, String value) {
        if (!closed) mpv.mpv_set_property_string(ctx, property, value);
    }

    /** A property as text, or null when mpv has no value for it yet. */
    public synchronized String get(String property) {
        if (closed) return null;
        Pointer value = mpv.mpv_get_property_string(ctx, property);
        if (value == null) return null;
        try {
            return value.getString(0, "UTF-8");
        } finally {
            mpv.mpv_free(value);
        }
    }

    /** The size of the area the picture is shown in. Frames are never drawn larger than the video itself. */
    public void setTargetSize(int width, int height) {
        targetWidth = Math.max(16, width);
        targetHeight = Math.max(16, height);
    }

    /** The longest wait between two frames since this was last asked, in milliseconds: a stutter shows up here. */
    public long takeLongestGapMillis() {
        long gap = longestGapNanos;
        longestGapNanos = 0;
        return gap / 1_000_000;
    }

    public long framesRendered() {
        return rendered;
    }

    private void renderLoop() {
        Memory size = new Memory(8);
        Memory stride = new Memory(Native.SIZE_T_SIZE);
        Memory format = cString("bgr0");
        Memory block = null;
        Pointer pixels = null;
        long lastFrame = 0;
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
            if (pixels == null || wanted[0] != width || wanted[1] != height) {
                width = wanted[0];
                height = wanted[1];
                // mpv is quickest with rows and start address on 64-byte boundaries.
                block = new Memory((long) strideOf(width) * height + 64);
                pixels = block.share((64 - Pointer.nativeValue(block) % 64) % 64);
            }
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
                status.onStatus("Drawing failed: " + mpv.mpv_error_string(result));
                continue;
            }
            long now = System.nanoTime();
            if (lastFrame != 0) longestGapNanos = Math.max(longestGapNanos, now - lastFrame);
            lastFrame = now;
            rendered++;
            frames.onFrame(pixels, width, height, rowBytes);
        }
        mpv.mpv_render_context_set_update_callback(render, null, null);
        mpv.mpv_render_context_free(render);
    }

    /** The video's own shape and size, or smaller if the window is. */
    private int[] frameSize() {
        int videoWidth = number(get("dwidth"));
        int videoHeight = number(get("dheight"));
        if (videoWidth <= 0 || videoHeight <= 0) return null;
        double scale = Math.min(1.0, Math.min(targetWidth / (double) videoWidth, targetHeight / (double) videoHeight));
        return new int[] {
            Math.max(2, (int) Math.round(videoWidth * scale)), Math.max(2, (int) Math.round(videoHeight * scale)),
        };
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
            if (id == EVENT_START_FILE) status.onStatus("Opening the channel…");
            if (id == EVENT_FILE_LOADED) status.onStatus("");
            if (id == EVENT_LOG_MESSAGE && data != null) {
                // struct { const char *prefix, *level, *text; … }
                log.onStatus("mpv " + text(data, 0) + ": " + text(data, 2).strip());
            }
            if (id == EVENT_END_FILE && data != null) {
                // struct { int reason; int error; … }; reason 4 is an error
                int reason = data.getInt(0);
                status.onStatus(reason == 4
                    ? "The channel stopped: " + mpv.mpv_error_string(data.getInt(4))
                    : "The channel ended.");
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
        synchronized (this) {
            closed = true;
            if (!renderThread.isAlive() && !eventThread.isAlive()) mpv.mpv_terminate_destroy(ctx);
        }
    }
}
