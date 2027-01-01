/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
/*
 * The parts of Android's player library that the shared code names, in the same shape, so that the
 * player screens and the stream diagnostics build unchanged on top of mpv.
 */
package androidx.media3.common

object C {
    const val TIME_UNSET = Long.MIN_VALUE + 1
    const val TRACK_TYPE_AUDIO = 1
    const val TRACK_TYPE_VIDEO = 2
    const val TRACK_TYPE_TEXT = 3
}

class Format(val label: String? = null, val language: String? = null, val bitrate: Int = -1, val width: Int = -1, val height: Int = -1)

class VideoSize(val width: Int, val height: Int)

class Tracks(val groups: List<Group>) {
    /** One of mpv's tracks; [id] is mpv's own number for it. */
    class Group(val type: Int, val id: String, private val format: Format, private val selected: Boolean) {
        val length: Int get() = 1
        val isSupported: Boolean get() = true
        fun isTrackSupported(index: Int): Boolean = true
        fun isTrackSelected(index: Int): Boolean = selected
        fun getTrackFormat(index: Int): Format = format
    }

    companion object { val EMPTY = Tracks(emptyList()) }
}

interface Player {
    class PositionInfo(val mediaItemIndex: Int, val positionMs: Long)

    companion object {
        const val STATE_IDLE = 1
        const val STATE_BUFFERING = 2
        const val STATE_READY = 3
        const val STATE_ENDED = 4
        const val DISCONTINUITY_REASON_AUTO_TRANSITION = 0
        const val DISCONTINUITY_REASON_SEEK = 1
        const val DISCONTINUITY_REASON_SEEK_ADJUSTMENT = 2
        const val DISCONTINUITY_REASON_INTERNAL = 5
    }
}

class PlaybackException(message: String, cause: Throwable?, val errorCode: Int) : Exception(message, cause) {
    val errorCodeName: String get() = message ?: "error $errorCode"

    companion object {
        const val ERROR_CODE_UNSPECIFIED = 1000
        const val ERROR_CODE_BEHIND_LIVE_WINDOW = 1002
        const val ERROR_CODE_IO_NETWORK_CONNECTION_FAILED = 2001
        const val ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT = 2002
        const val ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE = 2003
        const val ERROR_CODE_PARSING_CONTAINER_MALFORMED = 3001
        const val ERROR_CODE_PARSING_MANIFEST_MALFORMED = 3002
        const val ERROR_CODE_DECODER_INIT_FAILED = 4001
        const val ERROR_CODE_DECODER_QUERY_FAILED = 4002
        const val ERROR_CODE_DECODING_FORMAT_UNSUPPORTED = 4005
        const val ERROR_CODE_DRM_UNSPECIFIED = 6000
        const val ERROR_CODE_DRM_SCHEME_UNSUPPORTED = 6001
        const val ERROR_CODE_DRM_PROVISIONING_FAILED = 6002
        const val ERROR_CODE_DRM_CONTENT_ERROR = 6003
        const val ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED = 6004
        const val ERROR_CODE_DRM_DISALLOWED_OPERATION = 6005
        const val ERROR_CODE_DRM_SYSTEM_ERROR = 6006
        const val ERROR_CODE_DRM_DEVICE_REVOKED = 6007
        const val ERROR_CODE_DRM_LICENSE_EXPIRED = 6008
    }
}
