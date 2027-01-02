/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.media3.exoplayer

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.analytics.AnalyticsListener
import app.opentv.desktop.DesktopLog
import app.opentv.desktop.DesktopVolume
import app.opentv.desktop.MpvPlayer
import app.opentv.desktop.MpvTracks
import app.opentv.desktop.StreamTest
import app.opentv.desktop.VideoFrames
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities

/**
 * mpv, behind the few parts of Android's player that the shared code uses.
 *
 * Called from the window's thread only, and never makes it wait: everything mpv is asked to do or
 * tell is done on a thread of its own, and the answers the screens read are the last ones it gave.
 */
class ExoPlayer(private val options: Map<String, String>, private val transfers: TransferListener?) {
    /** What to open. */
    class Item(
        val url: String,
        val headers: Map<String, String>,
        val startMillis: Long,
        val subtitleFile: String?,
    )

    val frames = VideoFrames()

    var onState: (Int) -> Unit = {}
    var onError: (PlaybackException) -> Unit = {}
    var onTracks: (Tracks) -> Unit = {}

    private val listeners = mutableListOf<AnalyticsListener>()
    private val worker = Executors.newSingleThreadScheduledExecutor { Thread(it, "mpv-control").apply { isDaemon = true } }

    // ---- Used on the worker only
    private var mpv: MpvPlayer? = null
    private var lastPoll = 0L
    private var lastTracks = ""
    private var droppedSeen = 0L
    private var lastReport = 0L
    private var loadedUrl = ""

    // ---- Used on the window's thread only
    private var released = false
    /** Counts what was asked for, so that an answer about the channel before is not taken for this one. */
    private var request = 0
    private var ready = false
    private var size = VideoSize(0, 0)
    var currentUrl: String? = null
        private set

    @Volatile private var stats = Stats()
    /** Loads handed to mpv that it has not started on yet; until it does, what it says is about the one before. */
    @Volatile private var unstarted = 0
    /** The [request] the worker last gave to mpv. */
    @Volatile private var loaded = 0

    private data class Stats(
        val positionMillis: Long = 0,
        val durationMillis: Long = C.TIME_UNSET,
        val cachedMillis: Long = 0,
        val waiting: Boolean = false,
        val seekable: Boolean = false,
    )

    init {
        worker.scheduleWithFixedDelay({ runCatching(::poll).onFailure { DesktopLog.write("mpv poll", it) } }, 250, 250, TimeUnit.MILLISECONDS)
        DesktopVolume.add(this)
    }

    // ---- What the screens read and set

    var playbackState: Int = Player.STATE_IDLE
        private set

    var playWhenReady: Boolean = true
        set(value) {
            field = value
            command { set("pause", if (value) "no" else "yes") }
        }

    /** What the screens ask for, 0 to 1. The person's own volume comes on top of it. */
    var volume: Float = 1f
        set(value) {
            field = value
            applyVolume()
        }

    val isPlaying: Boolean get() = playbackState == Player.STATE_READY && playWhenReady
    val duration: Long get() = stats.durationMillis
    val currentPosition: Long get() = stats.positionMillis
    val bufferedPosition: Long get() = stats.positionMillis + stats.cachedMillis
    val totalBufferedDuration: Long get() = stats.cachedMillis
    val currentLiveOffset: Long get() = C.TIME_UNSET
    val isCurrentMediaItemSeekable: Boolean get() = stats.seekable

    fun addAnalyticsListener(listener: AnalyticsListener) {
        listeners += listener
    }

    internal fun applyVolume() {
        val level = volume * DesktopVolume.level
        command { set("volume", level.toString()) }
    }

    fun setTargetSize(width: Int, height: Int) {
        mpv?.setTargetSize(width, height)
        wantedWidth = width
        wantedHeight = height
    }

    @Volatile private var wantedWidth = 1280
    @Volatile private var wantedHeight = 720

    /** One of mpv's own figures, for the log. Not for the window's thread. */
    fun figure(name: String): String? = mpv?.get(name)

    // ---- What the controller does with it

    fun load(item: Item) {
        if (released) return
        val number = ++request
        currentUrl = item.url
        ready = false
        size = VideoSize(0, 0)
        stats = Stats()
        lastHttpError = 0
        frames.clear()
        changeState(Player.STATE_BUFFERING)
        val level = volume * DesktopVolume.level
        playWhenReady = true
        worker.execute {
            val player = try {
                engine()
            } catch (e: Throwable) {
                DesktopLog.write("mpv could not start", e)
                val text = if (e is UnsatisfiedLinkError) MISSING else "The video player could not start: ${e.message}"
                later(number) { fail(PlaybackException(text, null, PlaybackException.ERROR_CODE_UNSPECIFIED)) }
                return@execute
            }
            lastTracks = ""
            droppedSeen = 0
            lastReport = 0
            player.set("volume", level.toString())
            player.set("pause", "no")
            player.set("user-agent", item.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value.orEmpty())
            player.command("change-list", "http-header-fields", "clr", "")
            item.headers.filterKeys { !it.equals("User-Agent", true) }.forEach { (name, value) ->
                player.command("change-list", "http-header-fields", "append", "$name: $value")
            }
            player.set("start", if (item.startMillis > 0) (item.startMillis / 1000.0).toString() else "none")
            player.command("change-list", "sub-files", "clr", "")
            item.subtitleFile?.let { player.command("change-list", "sub-files", "append", it) }
            unstarted++
            loaded = number
            loadedUrl = item.url
            player.command("loadfile", item.url)
        }
    }

    fun stop() {
        request++
        currentUrl = null
        ready = false
        stats = Stats()
        frames.clear()
        changeState(Player.STATE_IDLE)
        command { command("stop") }
    }

    fun release() {
        if (released) return
        stop()
        released = true
        DesktopVolume.remove(this)
        worker.execute {
            mpv?.close()
            mpv = null
        }
        worker.shutdown()
        frames.clear()
    }

    fun seekTo(positionMillis: Long) {
        stats = stats.copy(positionMillis = positionMillis)
        command { command("seek", (positionMillis.coerceAtLeast(0) / 1000.0).toString(), "absolute") }
    }

    fun seekBy(millis: Long) = command { command("seek", (millis / 1000.0).toString(), "relative") }

    /** To the newest thing that has arrived, less a little so that it doesn't stop at once. */
    fun seekToLive() = command {
        get("demuxer-cache-time")?.toDoubleOrNull()?.let { command("seek", (it - 4).coerceAtLeast(0.0).toString(), "absolute") }
    }

    /** [id] is mpv's track number, "auto" or "no". */
    fun selectTrack(type: Int, id: String) {
        val property = when (type) {
            C.TRACK_TYPE_AUDIO -> "aid"
            C.TRACK_TYPE_TEXT -> "sid"
            else -> "vid"
        }
        command { set(property, id) }
    }

    // ---- mpv's side

    /** Any of mpv's own commands, for the self-test. */
    fun tell(vararg words: String) = command { command(*words) }

    private fun command(action: MpvPlayer.() -> Unit) {
        if (!released) worker.execute { mpv?.let { runCatching { it.action() } } }
    }

    private fun engine(): MpvPlayer = mpv ?: MpvPlayer(options + EXTRA, frames::show, events).also {
        it.setTargetSize(wantedWidth, wantedHeight)
        mpv = it
        DesktopLog.write("video: ${it.get("mpv-version")}")
    }

    /** Runs [action] on the window's thread, if [number] is still what is wanted. */
    private fun later(number: Int, action: () -> Unit) = SwingUtilities.invokeLater {
        if (!released && number == request) action()
    }

    private val events = object : MpvPlayer.Events {
        override fun onStart() {
            if (unstarted > 0) unstarted--
            if (unstarted == 0) frames.reopen()
        }

        override fun onPlaying() {
            if (unstarted == 0) later(loaded) { arrived() }
        }

        override fun onEnd(reason: Int, error: Int, text: String) {
            if (unstarted > 0) return
            if (reason == MpvPlayer.END_FINISHED) later(loaded) { changeState(Player.STATE_ENDED) }
            if (reason == MpvPlayer.END_ERROR) {
                val number = loaded
                val code = when (error) {
                    MpvPlayer.ERROR_LOADING -> PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                    MpvPlayer.ERROR_FORMAT, MpvPlayer.ERROR_NOTHING -> PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                    else -> PlaybackException.ERROR_CODE_UNSPECIFIED
                }
                // What the server answered can arrive just after the news that it failed.
                runCatching {
                    worker.schedule({
                        val status = lastHttpError
                        later(number) {
                            fail(PlaybackException(text, if (status > 0) HttpDataSource.InvalidResponseCodeException(status) else null, code))
                        }
                    }, 200, TimeUnit.MILLISECONDS)
                }
            }
        }

        override fun onLog(line: String) {
            HTTP_ERROR.find(line)?.let { lastHttpError = it.groupValues[1].toInt() }
            DesktopLog.write(line)
        }
    }

    private fun arrived() {
        ready = true
        changeState(Player.STATE_READY)
    }

    private fun changeState(state: Int) {
        if (state == playbackState) return
        playbackState = state
        listeners.forEach { it.onPlaybackStateChanged(AnalyticsListener.EventTime, state) }
        onState(state)
    }

    private fun fail(error: PlaybackException) {
        ready = false
        playbackState = Player.STATE_IDLE
        listeners.forEach { it.onPlayerError(AnalyticsListener.EventTime, error) }
        onError(error)
    }

    /** Four times a second: asks mpv how things are going and passes on what has changed. */
    private fun poll() {
        val player = mpv ?: return
        val number = loaded
        if (number == 0 || unstarted > 0) return
        val now = System.nanoTime()
        val seconds = if (lastPoll == 0L) 0.25 else (now - lastPoll) / 1e9
        lastPoll = now

        fun millis(name: String): Long? = player.get(name)?.toDoubleOrNull()?.let { (it * 1000).toLong() }
        val fresh = Stats(
            positionMillis = millis("time-pos") ?: 0,
            durationMillis = millis("duration") ?: C.TIME_UNSET,
            cachedMillis = millis("demuxer-cache-duration") ?: 0,
            waiting = player.get("paused-for-cache") == "yes",
            seekable = player.get("seekable") == "yes",
        )
        val bytes = ((player.get("cache-speed")?.toDoubleOrNull() ?: 0.0) * seconds).toInt()
        val dropped = (player.get("frame-drop-count")?.toLongOrNull() ?: 0) + (player.get("decoder-frame-drop-count")?.toLongOrNull() ?: 0)
        val newlyDropped = (dropped - droppedSeen).coerceAtLeast(0).toInt()
        droppedSeen = dropped
        val picture = VideoSize(player.get("width")?.toIntOrNull() ?: 0, player.get("height")?.toIntOrNull() ?: 0)
        val list = player.get("track-list").orEmpty()
        val tracks = if (list != lastTracks) MpvTracks.parse(list) else null
        lastTracks = list

        if (picture.width > 0 && fresh.positionMillis > 0 && !fresh.waiting) StreamTest.playing(loadedUrl, player::get)
        if (now - lastReport > 60_000_000_000L && fresh.positionMillis > 5_000) {
            lastReport = now
            DesktopLog.write(
                "playing ${picture.width}x${picture.height} ${player.get("video-format")} at ${player.get("estimated-vf-fps")?.take(5)} frames a second, " +
                    "decoder ${player.get("hwdec-current")?.takeIf { it != "no" } ?: "processor only"}, $dropped frames dropped, " +
                    "sound off by ${player.get("avsync")?.take(6)} s, ${fresh.cachedMillis / 1000} s ready",
            )
        }

        if (bytes > 0) transfers?.onBytesTransferred(Source, DataSpec(), true, bytes)
        later(number) {
            stats = fresh
            if (ready) changeState(if (fresh.waiting) Player.STATE_BUFFERING else if (playbackState == Player.STATE_BUFFERING) Player.STATE_READY else playbackState)
            if (newlyDropped > 0) listeners.forEach { it.onDroppedVideoFrames(AnalyticsListener.EventTime, newlyDropped, 250) }
            if (picture.width > 0 && (picture.width != size.width || picture.height != size.height)) {
                size = picture
                listeners.forEach { it.onVideoSizeChanged(AnalyticsListener.EventTime, picture) }
            }
            tracks?.let(onTracks)
        }
    }

    private object Source : DataSource

    private companion object {
        /**
         * What a server last refused with. Shared, because of several mpv players in one program
         * only the first is told about network errors, whichever of them was asking.
         */
        @Volatile var lastHttpError = 0

        /** More mpv settings, as "name=value,name=value", for testing. */
        val EXTRA = System.getenv("IPTV_MPV").orEmpty().split(',').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val HTTP_ERROR = Regex("HTTP error (\\d{3})")
        const val MISSING = "The video player, libmpv, is not installed. On Linux: sudo apt install libmpv2 (or libmpv1)."
    }
}
