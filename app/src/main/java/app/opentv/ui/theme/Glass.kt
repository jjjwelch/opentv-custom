/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import kotlin.math.exp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The frosted glass menu style.
 *
 * Everything is worked out from the color theme's accent: a deep backdrop in the accent's own hue
 * with softer glows a little to either side of it, and see-through panels on top. So every color
 * theme gets a matching background, and a new theme needs nothing extra here.
 *
 * There is no live blur, which a TV box could not keep up with. The backdrop is already soft, so
 * plain see-through panels over it look frosted. It is painted once into a small picture and
 * stretched, which costs one image per frame however busy the guide is.
 */
internal data class GlassPalette(
    val base: Color,
    val glows: List<Color>,
    /** Solid, for dialogs and menus: they float over other content and must not show it through. */
    val solid: Color,
)

/** The backdrop's colors in the current theme, or null in the solid menu style. */
internal val LocalGlass = staticCompositionLocalOf<GlassPalette?> { null }

/** A dialog's background: solid in either menu style. */
val dialogSurface: Color
    @Composable @ReadOnlyComposable
    get() = LocalGlass.current?.solid ?: MaterialTheme.colorScheme.surface

internal fun glassPalette(accent: Color, dark: Boolean): GlassPalette {
    val (hue, saturation) = hueAndSaturation(accent)
    // Muted: strong color belongs to the accent, not to a wall of background. Grays stay gray.
    val tint = (saturation * 0.55f).coerceAtMost(0.46f)
    fun tone(shift: Float, amount: Float, lightness: Float) =
        Color.hsl((hue + shift + 360f) % 360f, (tint * amount).coerceIn(0f, 1f), lightness)
    return if (dark) {
        GlassPalette(
            base = tone(0f, 0.95f, 0.075f),
            glows = listOf(tone(0f, 1f, 0.19f), tone(32f, 0.85f, 0.15f), tone(-28f, 0.8f, 0.13f)),
            solid = tone(0f, 0.7f, 0.13f),
        )
    } else {
        GlassPalette(
            base = tone(0f, 0.9f, 0.92f),
            glows = listOf(tone(0f, 1f, 0.82f), tone(32f, 0.9f, 0.85f), tone(-28f, 0.9f, 0.88f)),
            solid = tone(0f, 0.6f, 0.97f),
        )
    }
}

/** [scheme] with see-through surfaces, for use over [FrostedBackdrop]. */
internal fun glassScheme(scheme: ColorScheme, palette: GlassPalette, dark: Boolean): ColorScheme =
    if (dark) {
        scheme.copy(
            background = palette.base,
            surface = Color.White.copy(alpha = 0.12f),
            surfaceVariant = Color.White.copy(alpha = 0.09f),
            onBackground = Color(0xFFF6F6FA),
            onSurface = Color(0xFFF6F6FA),
            onSurfaceVariant = Color(0xFFD6D7E0),
            primaryContainer = scheme.primary.copy(alpha = 0.28f),
            onPrimaryContainer = Color.White,
            outline = Color.White.copy(alpha = 0.26f),
            surfaceContainerHighest = Color.White.copy(alpha = 0.12f),
            surfaceContainerHigh = palette.solid,
            surfaceContainer = palette.solid,
            surfaceContainerLow = palette.solid,
        )
    } else {
        scheme.copy(
            // A shade deeper than usual: the tinted background is darker than plain white.
            primary = lerp(scheme.primary, Color.Black, 0.22f),
            background = palette.base,
            surface = Color.White.copy(alpha = 0.62f),
            surfaceVariant = Color.White.copy(alpha = 0.48f),
            onSurfaceVariant = Color(0xFF3B3F4D),
            primaryContainer = scheme.primary.copy(alpha = 0.24f),
            onPrimaryContainer = Color(0xFF13141A),
            outline = Color.Black.copy(alpha = 0.24f),
            surfaceContainerHighest = Color.White.copy(alpha = 0.62f),
            surfaceContainerHigh = palette.solid,
            surfaceContainer = palette.solid,
            surfaceContainerLow = palette.solid,
        )
    }

/** The soft background behind the glass. Nothing is drawn in the solid menu style. */
@Composable
fun FrostedBackdrop() {
    val palette = LocalGlass.current ?: return
    // Off the main thread; until it is ready (a few frames) the plain base color shows.
    val picture by produceState<ImageBitmap?>(null, palette) {
        value = withContext(Dispatchers.Default) { paintBackdrop(palette) }
    }
    picture?.let {
        Image(
            bitmap = it,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            filterQuality = FilterQuality.Low,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private const val BACKDROP_WIDTH = 320
private const val BACKDROP_HEIGHT = 180

/** Where each glow sits (0..1 across and down), how far it spreads and how strong it is. */
private val GLOW_SPOTS = listOf(
    floatArrayOf(0.18f, 0.10f, 0.42f, 1f),
    floatArrayOf(0.92f, 0.30f, 0.38f, 1f),
    floatArrayOf(0.55f, 1.05f, 0.40f, 1f),
)

private fun paintBackdrop(palette: GlassPalette): ImageBitmap {
    val pixels = IntArray(BACKDROP_WIDTH * BACKDROP_HEIGHT)
    val base = palette.base
    // A touch of noise hides the banding that dark, slow gradients show on a big screen.
    val noise = java.util.Random(7)
    for (y in 0 until BACKDROP_HEIGHT) {
        for (x in 0 until BACKDROP_WIDTH) {
            var r = base.red
            var g = base.green
            var b = base.blue
            palette.glows.forEachIndexed { i, glow ->
                val (cx, cy, spread, strength) = GLOW_SPOTS[i]
                val dx = x / BACKDROP_WIDTH.toFloat() - cx
                val dy = (y / BACKDROP_HEIGHT.toFloat() - cy) * 9f / 16f
                val amount = strength * exp(-(dx * dx + dy * dy) / (2f * spread * spread * 0.5f))
                r += (glow.red - r) * amount
                g += (glow.green - g) * amount
                b += (glow.blue - b) * amount
            }
            val grain = (noise.nextFloat() - 0.5f) / 170f
            pixels[y * BACKDROP_WIDTH + x] = Color(
                (r + grain).coerceIn(0f, 1f), (g + grain).coerceIn(0f, 1f), (b + grain).coerceIn(0f, 1f),
            ).toArgb()
        }
    }
    return Bitmap.createBitmap(pixels, BACKDROP_WIDTH, BACKDROP_HEIGHT, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun hueAndSaturation(color: Color): Pair<Float, Float> {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    val range = max - min
    if (range < 0.001f) return 0f to 0f
    val hue = 60f * when (max) {
        color.red -> ((color.green - color.blue) / range).mod(6f)
        color.green -> (color.blue - color.red) / range + 2f
        else -> (color.red - color.green) / range + 4f
    }
    val lightness = (max + min) / 2f
    return hue to range / (1f - kotlin.math.abs(2f * lightness - 1f))
}
