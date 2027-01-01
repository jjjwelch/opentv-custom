/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.media3.ui

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.exoplayer.ExoPlayer

class AspectRatioFrameLayout {
    companion object {
        const val RESIZE_MODE_FIT = 0
        const val RESIZE_MODE_FILL = 3
        const val RESIZE_MODE_ZOOM = 4
    }
}

/** Where a player's picture goes. Drawn by MpvPicture. */
class PlayerView(context: Context) : View(context) {
    var player: ExoPlayer? by mutableStateOf(null)
    var resizeMode: Int by mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    var useController: Boolean = false
    val subtitleView: SubtitleView? = null

    fun setShutterBackgroundColor(color: Int) = Unit
}

class SubtitleView {
    fun setUserDefaultStyle() = Unit
    fun setUserDefaultTextSize() = Unit
}
