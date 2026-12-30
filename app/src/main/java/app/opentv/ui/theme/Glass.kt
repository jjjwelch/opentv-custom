/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.RoundedCornerShape
import app.opentv.core.AppSettings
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
 * The see-through menu styles: frosted glass, Aero glass, sci-fi glass and the clear overlay.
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
    /** Which see-through style this is for; never SOLID. */
    val style: AppSettings.MenuStyle = AppSettings.MenuStyle.FROSTED,
    val dark: Boolean = true,
)

/** The backdrop's colors in the current theme, or null in the solid menu style. */
internal val LocalGlass = staticCompositionLocalOf<GlassPalette?> { null }

/** Square panels with corner brackets. */
internal val isSciFi: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalGlass.current?.style == AppSettings.MenuStyle.SCIFI

/** The guide drawn over the full-size video. */
internal val isClearOverlay: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalGlass.current?.style == AppSettings.MenuStyle.CLEAR

/** A panel's or button's corners: rounded by [radius], or square in the sci-fi style. */
@Composable
@ReadOnlyComposable
internal fun menuShape(radius: Dp): Shape = when (LocalGlass.current?.style) {
    AppSettings.MenuStyle.SCIFI -> RectangleShape
    AppSettings.MenuStyle.AERO -> RoundedCornerShape(minOf(radius, 8.dp))
    else -> RoundedCornerShape(radius)
}

/** The same for the guide's cells, with nothing made anew for each of them. */
@Composable
@ReadOnlyComposable
internal fun guideCellShape(): Shape = when (LocalGlass.current?.style) {
    AppSettings.MenuStyle.SCIFI -> RectangleShape
    AppSettings.MenuStyle.AERO -> AERO_CELL
    else -> ROUND_CELL
}

private val AERO_CELL = RoundedCornerShape(6.dp)
private val ROUND_CELL = RoundedCornerShape(9.dp)

/** Aero's gloss: a bright upper half ending in a sharp line, and a deeper lower half. */
internal class Gloss(val shine: Brush, val sheen: Brush, val edge: Color)

private val DARK_GLOSS = Gloss(
    shine = Brush.verticalGradient(
        // Most of the shine is spent before it reaches the text.
        0f to Color.White.copy(alpha = 0.28f),
        0.22f to Color.White.copy(alpha = 0.08f),
        0.48f to Color.White.copy(alpha = 0.03f),
        0.5f to Color.Black.copy(alpha = 0.2f),
        1f to Color.Black.copy(alpha = 0.02f),
    ),
    sheen = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.16f),
        0.38f to Color.White.copy(alpha = 0.05f),
        0.39f to Color.White.copy(alpha = 0.01f),
        1f to Color.White.copy(alpha = 0.06f),
    ),
    edge = Color.White.copy(alpha = 0.38f),
)

private val LIGHT_GLOSS = Gloss(
    shine = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.6f),
        0.48f to Color.White.copy(alpha = 0.15f),
        0.5f to Color.Black.copy(alpha = 0.07f),
        1f to Color.Transparent,
    ),
    sheen = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.6f),
        0.38f to Color.White.copy(alpha = 0.2f),
        0.39f to Color.Transparent,
        1f to Color.White.copy(alpha = 0.2f),
    ),
    edge = Color.Black.copy(alpha = 0.2f),
)

/** The gloss to draw over panels and cells, or null outside the Aero style. */
internal val aeroGloss: Gloss?
    @Composable @ReadOnlyComposable
    get() = LocalGlass.current?.takeIf { it.style == AppSettings.MenuStyle.AERO }?.let { if (it.dark) DARK_GLOSS else LIGHT_GLOSS }

/** [gloss] over the fill, with a light glass edge. Large panels get a slanted sheen instead. */
internal fun Modifier.glossy(gloss: Gloss?, shape: Shape, large: Boolean = false): Modifier =
    if (gloss == null) this else background(if (large) gloss.sheen else gloss.shine, shape).border(1.dp, gloss.edge, shape)

/** The outline of whatever has the cursor: nearly white on Aero, where the accent alone would sink into the gloss. */
internal val cursorOutline: Color
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.primary.let {
        if (LocalGlass.current?.let { g -> g.dark && g.style == AppSettings.MenuStyle.AERO } == true) lerp(it, Color.White, 0.65f) else it
    }

/** Corner brackets at the top left and bottom right, in the sci-fi style only. Drawn over the fill. */
@Composable
internal fun Modifier.sciFiBrackets(
    color: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
    arm: Dp = 14.dp,
    thickness: Dp = 2.dp,
): Modifier = if (isSciFi) drawBehind { drawBrackets(color, arm.toPx(), thickness.toPx()) } else this

/** The same for the guide's many cells, which have already looked the style up. */
internal fun Modifier.brackets(color: Color?, focused: Boolean): Modifier =
    if (color == null) this else drawBehind {
        drawBrackets(color, (if (focused) 16.dp else 11.dp).toPx(), (if (focused) 3.dp else 1.5.dp).toPx())
    }

private fun DrawScope.drawBrackets(color: Color, arm: Float, thickness: Float) {
    val across = minOf(arm, size.width)
    val down = minOf(arm, size.height)
    drawRect(color, Offset.Zero, Size(across, thickness))
    drawRect(color, Offset.Zero, Size(thickness, down))
    drawRect(color, Offset(size.width - across, size.height - thickness), Size(across, thickness))
    drawRect(color, Offset(size.width - thickness, size.height - down), Size(thickness, down))
}

/** A dialog's background: solid in either menu style. */
val dialogSurface: Color
    @Composable @ReadOnlyComposable
    get() = LocalGlass.current?.solid ?: MaterialTheme.colorScheme.surface

internal fun glassPalette(
    accent: Color,
    dark: Boolean,
    style: AppSettings.MenuStyle = AppSettings.MenuStyle.FROSTED,
): GlassPalette {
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
            style = style,
        )
    } else {
        GlassPalette(
            base = tone(0f, 0.9f, 0.92f),
            glows = listOf(tone(0f, 1f, 0.82f), tone(32f, 0.9f, 0.85f), tone(-28f, 0.9f, 0.88f)),
            solid = tone(0f, 0.6f, 0.97f),
            style = style,
            dark = false,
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
