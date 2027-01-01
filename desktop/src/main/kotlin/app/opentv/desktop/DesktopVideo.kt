/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import android.app.DesktopApplication
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sun.jna.Pointer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Pixmap
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

/** The newest frame, as something the window can draw. Written by mpv's thread, drawn by the window's. */
class VideoFrames {
    var latest by mutableStateOf<Image?>(null)
        private set

    private var open = true

    /** With the memory each is drawn from, which must not be given back while it might be. */
    private val recent = ArrayDeque<Pair<Image, Pointer>>()

    @Synchronized
    fun show(pixels: Pointer, width: Int, height: Int, stride: Int) {
        if (!open) return
        val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        val image = Image.makeFromPixmap(Pixmap.make(info, Pointer.nativeValue(pixels), stride))
        latest = image
        // Freed by hand, a few frames late so that one still being drawn is never pulled away.
        recent.addLast(image to pixels)
        if (recent.size > 4) recent.removeFirst().first.close()
    }

    /** Blank until [reopen]: mpv may still be drawing the channel that was just left. */
    @Synchronized
    fun clear() {
        open = false
        latest = null
    }

    @Synchronized
    fun reopen() {
        open = true
    }
}

/** Draws a player's picture, so that anything can be put on top of it. */
@Composable
internal fun MpvPicture(view: PlayerView, modifier: Modifier) {
    val player = view.player ?: return
    Canvas(modifier.clipToBounds().onSizeChanged { player.setTargetSize(it.width, it.height) }) {
        val image = player.frames.latest ?: return@Canvas
        val across = size.width / image.width
        val down = size.height / image.height
        val (x, y) = when (view.resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> across to down
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> maxOf(across, down).let { it to it }
            else -> minOf(across, down).let { it to it }
        }
        val width = image.width * x
        val height = image.height * y
        val target = Rect.makeXYWH((size.width - width) / 2, (size.height - height) / 2, width, height)
        // mpv leaves the see-through part of each dot empty, which some graphics drivers take at its
        // word: without black underneath, whatever is behind the picture would shine through.
        drawRect(Color.Black, Offset(target.left, target.top), Size(width, height))
        drawIntoCanvas {
            it.nativeCanvas.drawImageRect(
                image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), target, SamplingMode.LINEAR, null, true,
            )
        }
    }
}

/** The person's own volume, on top of whatever the screens ask for. */
object DesktopVolume {
    private val prefs = DesktopApplication.getSharedPreferences("desktop", Context.MODE_PRIVATE)
    private val players = mutableSetOf<ExoPlayer>()
    private var percent = prefs.getInt("volume", 100)
    private var muted = false

    val level: Int get() = if (muted) 0 else percent

    fun add(player: ExoPlayer) { players += player }
    fun remove(player: ExoPlayer) { players -= player }

    fun change(by: Int) {
        muted = false
        percent = (percent + by).coerceIn(0, 100)
        prefs.edit().putInt("volume", percent).apply()
        tell("Volume $percent")
    }

    fun toggleMute() {
        muted = !muted
        tell(if (muted) "Muted" else "Volume $percent")
    }

    private fun tell(text: String) {
        players.toList().forEach { it.applyVolume() }
        DesktopMessages.show(text, 1_200)
    }
}

/** mpv's list of a stream's tracks, in the form the sound and subtitle menus read. */
internal object MpvTracks {
    fun parse(json: String): Tracks = runCatching {
        Tracks(
            Json.parseToJsonElement(json).jsonArray.mapNotNull { element ->
                val track = element.jsonObject
                fun text(name: String): String? = track[name]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
                val type = when (text("type")) {
                    "audio" -> C.TRACK_TYPE_AUDIO
                    "sub" -> C.TRACK_TYPE_TEXT
                    "video" -> C.TRACK_TYPE_VIDEO
                    else -> return@mapNotNull null
                }
                Tracks.Group(type, text("id") ?: return@mapNotNull null, Format(text("title"), text("lang")), text("selected") == "true")
            },
        )
    }.getOrDefault(Tracks.EMPTY)
}
