/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.media3.exoplayer.analytics

import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.IOException

interface AnalyticsListener {
    object EventTime

    fun onPlaybackStateChanged(eventTime: EventTime, state: Int) = Unit
    fun onPlayerError(eventTime: EventTime, error: PlaybackException) = Unit
    fun onLoadError(eventTime: EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData, error: IOException, wasCanceled: Boolean) = Unit
    fun onPositionDiscontinuity(eventTime: EventTime, oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) = Unit
    fun onAudioSinkError(eventTime: EventTime, audioSinkError: Exception) = Unit
    fun onDroppedVideoFrames(eventTime: EventTime, droppedFrames: Int, elapsedMs: Long) = Unit
    fun onVideoInputFormatChanged(eventTime: EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) = Unit
    fun onVideoSizeChanged(eventTime: EventTime, videoSize: VideoSize) = Unit
    fun onBandwidthEstimate(eventTime: EventTime, totalLoadTimeMs: Int, totalBytesLoaded: Long, bitrateEstimate: Long) = Unit
}
