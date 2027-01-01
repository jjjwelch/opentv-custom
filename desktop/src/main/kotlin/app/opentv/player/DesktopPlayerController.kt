/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import app.opentv.core.AppSettings
import app.opentv.core.BufferPreset
import app.opentv.core.DecoderPreference
import app.opentv.diagnostics.PlaybackBusy
import app.opentv.diagnostics.StreamHealthRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * The desktop's version of the Android app's PlayerController: the same class as far as the screens
 * can tell, with mpv doing the playing. Switching, retrying and giving up follow the same rules.
 */
class PlayerController(
    context: Context,
    private val scope: CoroutineScope,
    @Suppress("UNUSED_PARAMETER") httpClient: OkHttpClient,
    subtitlesEnabled: Boolean = true,
    private val preview: Boolean = false,
    private val dvr: Boolean = false,
    private val diagnostics: StreamHealthRecorder? = null,
    bufferPreset: BufferPreset = AppSettings.get(context).bufferPreset.value,
) {
    sealed interface State {
        data object Idle : State
        data class Buffering(val title: String) : State
        data class Playing(val title: String) : State
        data object Ended : State
        data class Error(val title: String, val message: String, val canRetry: Boolean) : State
    }

    data class Request(
        val url: String,
        val title: String,
        val userAgent: String,
        val startPositionMillis: Long = 0L,
        val isLive: Boolean = true,
        val channelId: Long = 0,
        val sourceId: Long = 0,
        val groupKey: String = "",
        val externalSubtitleUri: Uri? = null,
        val externalSubtitleMimeType: String? = null,
        val externalSubtitleLabel: String? = null,
    )

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _tracks = MutableStateFlow(Tracks.EMPTY)
    val tracks: StateFlow<Tracks> = _tracks.asStateFlow()

    private var switchJob: Job? = null
    private var current: Request? = null
    private var consecutiveFailures = 0
    private var reachedReady = false

    var isAudioDisabled: Boolean = false
        private set

    private val buffer = if (preview || dvr) BufferPreset.DEFAULT else bufferPreset

    val player = ExoPlayer(
        options = buildMap {
            put("sid", if (subtitlesEnabled) "auto" else "no")
            put("slang", java.util.Locale.getDefault().language)
            // Closed captions inside the picture, which most American channels use.
            put("sub-create-cc-track", "yes")
            // Captions inside the picture say where their first line goes, and the rest follow below it:
            // with Windows' taller lettering the last one ran off the screen. Built up from the
            // bottom instead, with a margin, they always fit.
            put("sub-ass-override", "strip")
            put("sub-font-size", "44")
            put("sub-margin-y", "40")
            put("cache", "yes")
            put("cache-secs", ((if (dvr) DVR_MILLIS else buffer.maxBufferMillis.toLong()) / 1000).toString())
            put("cache-pause-wait", (buffer.rebufferMillis / 1000).toString())
            put("demuxer-max-bytes", "128MiB")
            // What has been shown is kept so that live TV can be paused and wound back.
            put("demuxer-max-back-bytes", if (dvr) "192MiB" else "8MiB")
            if (AppSettings.get(context).decoderPreference.value == DecoderPreference.SOFTWARE_FIRST) put("hwdec", "no")
        },
        transfers = diagnostics,
    )

    init {
        player.onTracks = { _tracks.value = it }
        player.onState = { playbackState ->
            val title = current?.title.orEmpty()
            _state.value = when (playbackState) {
                Player.STATE_BUFFERING -> State.Buffering(title)
                Player.STATE_READY -> {
                    consecutiveFailures = 0
                    reachedReady = true
                    State.Playing(title)
                }
                Player.STATE_ENDED -> State.Ended
                else -> _state.value
            }
        }
        player.onError = ::onPlayerError
        diagnostics?.attach(player)
    }

    private fun onPlayerError(error: PlaybackException) {
        consecutiveFailures++
        val request = current
        _state.value = State.Error(
            title = request?.title.orEmpty(),
            // Only the "no player installed" kind comes with words of its own.
            message = if (error.errorCode == PlaybackException.ERROR_CODE_UNSPECIFIED && error.cause == null && ' ' in error.errorCodeName) {
                error.errorCodeName
            } else {
                PlaybackErrors.describe(error)
            },
            canRetry = consecutiveFailures < MAX_AUTO_RESTARTS,
        )
        if (consecutiveFailures < MAX_AUTO_RESTARTS && request != null) {
            scope.launch {
                delay(AUTO_RESTART_DELAY_MILLIS)
                if (current == request) play(request, debounce = false, debounceMillis = null, restart = true)
            }
        }
    }

    fun play(request: Request, debounce: Boolean = true, debounceMillis: Long? = null) =
        play(request, debounce, debounceMillis, restart = false)

    private fun play(request: Request, debounce: Boolean, debounceMillis: Long?, restart: Boolean) {
        switchJob?.cancel()
        // Sound "Off" is a choice about one stream: a silent channel with no hint why would look broken.
        if (current?.url != request.url && isAudioDisabled) enableAudio()
        current = request
        PlaybackBusy.set(this, true)

        switchJob = scope.launch {
            if (debounce) delay(debounceMillis ?: if (preview) PREVIEW_SWITCH_DEBOUNCE_MILLIS else SWITCH_DEBOUNCE_MILLIS)
            // A restart keeps the count, so that a channel that is really down is given up on.
            if (!restart) consecutiveFailures = 0
            diagnostics?.onPlayRequested(request, restart)
            reachedReady = false
            val spec = StreamSpec.parse(request.url)
            if (spec.isWidevine || spec.isClearKey) {
                player.stop()
                _state.value = State.Error(request.title, "This channel is protected with DRM, which the desktop app can't play.", canRetry = false)
                return@launch
            }
            player.load(
                ExoPlayer.Item(
                    url = spec.url,
                    headers = spec.requestHeaders(request.userAgent),
                    startMillis = if (request.isLive) 0 else request.startPositionMillis,
                    subtitleFile = request.externalSubtitleUri?.let { uri ->
                        if (uri.scheme == "file") uri.path?.let { java.io.File(it).path } else uri.toString()
                    },
                ),
            )
            _state.value = State.Buffering(request.title)

            delay(STARTUP_TIMEOUT_MILLIS)
            if (current == request && !reachedReady && _state.value is State.Buffering) {
                player.stop()
                _state.value = State.Error(request.title, "This channel didn't start. It may be offline.", canRetry = true)
            }
        }
    }

    fun retry() {
        current?.let { play(it, debounce = false) }
    }

    /** Whether [request] is already what this player has open. */
    fun canReuse(request: Request): Boolean =
        current?.url == request.url && player.currentUrl == StreamSpec.parse(request.url).url &&
            (_state.value is State.Buffering || _state.value is State.Playing)

    fun setExternalSubtitle(uri: Uri, mimeType: String, label: String?) {
        val request = current ?: return
        player.selectTrack(C.TRACK_TYPE_TEXT, "auto")
        play(
            request.copy(
                startPositionMillis = player.currentPosition.coerceAtLeast(0L),
                externalSubtitleUri = uri,
                externalSubtitleMimeType = mimeType,
                externalSubtitleLabel = label,
            ),
            debounce = false,
        )
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        val first = _tracks.value.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT }
        player.selectTrack(C.TRACK_TYPE_TEXT, if (!enabled) "no" else first?.id ?: "auto")
    }

    fun selectTrack(group: Tracks.Group, trackIndex: Int) {
        if (group.type == C.TRACK_TYPE_AUDIO) isAudioDisabled = false
        player.selectTrack(group.type, group.id)
    }

    fun disableText() = player.selectTrack(C.TRACK_TYPE_TEXT, "no")

    fun disableAudio() {
        isAudioDisabled = true
        player.selectTrack(C.TRACK_TYPE_AUDIO, "no")
    }

    fun enableAudio() {
        isAudioDisabled = false
        player.selectTrack(C.TRACK_TYPE_AUDIO, "auto")
    }

    fun seekBackward() {
        if (isSeekable) player.seekBy(-SEEK_INCREMENT_MILLIS)
    }

    fun seekForward() {
        if (isSeekable) player.seekBy(SEEK_INCREMENT_MILLIS)
    }

    val isSeekable: Boolean get() = player.isCurrentMediaItemSeekable

    val backBufferMillis: Long get() = if (dvr) DVR_MILLIS else 0L

    fun seekToLive() = player.seekToLive()

    fun stop() {
        switchJob?.cancel()
        current = null
        PlaybackBusy.set(this, false)
        diagnostics?.onStopped()
        player.stop()
        _tracks.value = Tracks.EMPTY
        _state.value = State.Idle
    }

    fun release() {
        switchJob?.cancel()
        PlaybackBusy.set(this, false)
        diagnostics?.onStopped()
        player.release()
    }

    private companion object {
        const val SWITCH_DEBOUNCE_MILLIS = 350L
        const val PREVIEW_SWITCH_DEBOUNCE_MILLIS = 700L
        const val SEEK_INCREMENT_MILLIS = 15_000L
        const val MAX_AUTO_RESTARTS = 3
        const val STARTUP_TIMEOUT_MILLIS = 30_000L
        const val AUTO_RESTART_DELAY_MILLIS = 1_500L
        const val DVR_MILLIS = 120_000L
    }
}
