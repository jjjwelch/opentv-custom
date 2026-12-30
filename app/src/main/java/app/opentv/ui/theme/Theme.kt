/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.theme

import app.opentv.R
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.opentv.core.AppSettings

/**
 * A deliberately dark, low-chroma palette.
 *
 * This is a living-room app: it is looked at in a dark room, from three metres away, often
 * for hours. Bright surfaces and saturated accents that read well on a phone in daylight are
 * actively unpleasant on a 55" panel at night, so everything here is anchored near-black with
 * a single restrained accent used only for focus and selection.
 */
private val Accent = Color(0xFF7C93FF)
private val AccentDim = Color(0xFF4B5DB8)

private val DarkScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF0A0C14),
    primaryContainer = AccentDim,
    onPrimaryContainer = Color(0xFFE6EAFF),
    secondary = Color(0xFF9AA3C0),
    background = Color(0xFF07080C),
    onBackground = Color(0xFFE8EAF0),
    surface = Color(0xFF0D0F16),
    onSurface = Color(0xFFE8EAF0),
    surfaceVariant = Color(0xFF171A24),
    onSurfaceVariant = Color(0xFFA8AEC0),
    outline = Color(0xFF2A2F3D),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF1A0505),
)

/**
 * Light mode for anyone who wants it. By default TV boxes stay dark (a white living-room
 * screen at night is nobody's friend) — that default lives at the call site, so a user who
 * explicitly picks Light in settings gets it on any device.
 */
private val LightScheme = lightColorScheme(
    primary = Color(0xFF3B4FCC),
    onPrimary = Color.White,
    background = Color(0xFFFBFBFE),
    onBackground = Color(0xFF13141A),
    surface = Color.White,
    onSurface = Color(0xFF13141A),
    surfaceVariant = Color(0xFFEEF0F6),
    onSurfaceVariant = Color(0xFF4A4F60),
    outline = Color(0xFFD3D7E2),
)

private val ForestDarkScheme = DarkScheme.copy(
    primary = Color(0xFF9AC7A8),
    onPrimary = Color(0xFF1C3828),
    primaryContainer = Color(0xFF355A41),
    onPrimaryContainer = Color(0xFFDAF0DF),
    secondary = Color(0xFFBAD6C0),
)

private val ForestLightScheme = LightScheme.copy(
    primary = Color(0xFF386847),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8EADD),
    onPrimaryContainer = Color(0xFF102E1B),
    secondary = Color(0xFF526C59),
)

private val AmberDarkScheme = DarkScheme.copy(
    primary = Color(0xFFE4C37C),
    onPrimary = Color(0xFF3E2B05),
    primaryContainer = Color(0xFF674D1E),
    onPrimaryContainer = Color(0xFFF6E6BC),
    secondary = Color(0xFFDCC68E),
)

private val AmberLightScheme = LightScheme.copy(
    primary = Color(0xFF79580B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF0E3C0),
    onPrimaryContainer = Color(0xFF372600),
    secondary = Color(0xFF715F3B),
)

private val RoseDarkScheme = DarkScheme.copy(
    primary = Color(0xFFE8ADB1),
    onPrimary = Color(0xFF4B252A),
    primaryContainer = Color(0xFF653940),
    onPrimaryContainer = Color(0xFFF5DDE0),
    secondary = Color(0xFFDFB9BC),
)

private val RoseLightScheme = LightScheme.copy(
    primary = Color(0xFF8A4350),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF4DDE0),
    onPrimaryContainer = Color(0xFF38131C),
    secondary = Color(0xFF72545A),
)

/**
 * The bright accents: the three primary colours (red, yellow, blue) and the three secondaries
 * (orange, green, purple). Blue is the default scheme above; the other five are built here from
 * one accent each, a brighter tone for dark mode and a deeper one so it stays readable on white.
 */
private data class Accented(val dark: androidx.compose.material3.ColorScheme, val light: androidx.compose.material3.ColorScheme)

private fun accented(
    darkPrimary: Color, darkOnPrimary: Color, darkContainer: Color, darkOnContainer: Color,
    lightPrimary: Color, lightContainer: Color, lightOnContainer: Color,
) = Accented(
    dark = DarkScheme.copy(
        primary = darkPrimary,
        onPrimary = darkOnPrimary,
        primaryContainer = darkContainer,
        onPrimaryContainer = darkOnContainer,
        secondary = androidx.compose.ui.graphics.lerp(darkPrimary, Color(0xFF9AA3C0), 0.45f),
    ),
    light = LightScheme.copy(
        primary = lightPrimary,
        onPrimary = Color.White,
        primaryContainer = lightContainer,
        onPrimaryContainer = lightOnContainer,
        secondary = androidx.compose.ui.graphics.lerp(lightPrimary, Color(0xFF4A4F60), 0.45f),
    ),
)

private val Red = accented(
    Color(0xFFF2777A), Color(0xFF3B0A0C), Color(0xFF8C1D22), Color(0xFFFFDAD8),
    Color(0xFFB3261E), Color(0xFFFFDAD6), Color(0xFF410E0B),
)
private val Yellow = accented(
    Color(0xFFF5D547), Color(0xFF3A3000), Color(0xFF6B5A00), Color(0xFFFFF2B3),
    Color(0xFF7A6500), Color(0xFFFFF0A8), Color(0xFF241C00),
)
private val Green = accented(
    Color(0xFF6FD98A), Color(0xFF00391A), Color(0xFF1E6B3A), Color(0xFFB9F5C8),
    Color(0xFF1B7A3A), Color(0xFFB9F5C8), Color(0xFF00210D),
)
private val Orange = accented(
    Color(0xFFFFA45C), Color(0xFF3F1C00), Color(0xFF8A4A10), Color(0xFFFFDCC2),
    Color(0xFFA54F00), Color(0xFFFFDCC2), Color(0xFF341100),
)
private val Purple = accented(
    Color(0xFFC7A2FF), Color(0xFF2E0B5C), Color(0xFF5B3A99), Color(0xFFEBDCFF),
    Color(0xFF6A3FB5), Color(0xFFEBDCFF), Color(0xFF22005D),
)

// The wider palette: each built from one hue (see accented above).
private val TealAccent = accented(
    Color(0xFF89E6DD), Color(0xFF0D312D), Color(0xFF25746C), Color(0xFFDAF1EF),
    Color(0xFF20978C), Color(0xFFD8F3F0), Color(0xFF092A27),
)
private val CyanAccent = accented(
    Color(0xFF82DBED), Color(0xFF0A2C33), Color(0xFF1F6B7A), Color(0xFFD8EEF3),
    Color(0xFF178AA1), Color(0xFFD6F0F5), Color(0xFF06262D),
)
private val SkyAccent = accented(
    Color(0xFF7EC1F1), Color(0xFF092235), Color(0xFF1C557D), Color(0xFFD7E8F4),
    Color(0xFF1268A5), Color(0xFFD5E8F6), Color(0xFF051D2E),
)
private val IndigoAccent = accented(
    Color(0xFF8D94E2), Color(0xFF0E112F), Color(0xFF282E71), Color(0xFFDBDDF0),
    Color(0xFF252E93), Color(0xFFD9DBF2), Color(0xFF0A0D29),
)
private val LavenderAccent = accented(
    Color(0xFFAD90DF), Color(0xFF1B0F2E), Color(0xFF442B6E), Color(0xFFE3DCEF),
    Color(0xFF4E298E), Color(0xFFE3DAF1), Color(0xFF160B28),
)
private val MagentaAccent = accented(
    Color(0xFFE689E6), Color(0xFF310D31), Color(0xFF742574), Color(0xFFF1DAF1),
    Color(0xFF972097), Color(0xFFF3D8F3), Color(0xFF2A092A),
)
private val PinkAccent = accented(
    Color(0xFFED82B8), Color(0xFF330A1F), Color(0xFF7A1F4D), Color(0xFFF3D8E6),
    Color(0xFFA1175C), Color(0xFFF5D6E6), Color(0xFF2D061A),
)
private val CoralAccent = accented(
    Color(0xFFF18E7E), Color(0xFF350E09), Color(0xFF7D291C), Color(0xFFF4DBD7),
    Color(0xFFA52612), Color(0xFFF6DAD5), Color(0xFF2E0B05),
)
private val CrimsonAccent = accented(
    Color(0xFFEA8696), Color(0xFF320B12), Color(0xFF772230), Color(0xFFF2D9DD),
    Color(0xFF9C1C31), Color(0xFFF4D7DC), Color(0xFF2B080E),
)
private val GoldAccent = accented(
    Color(0xFFF1D27E), Color(0xFF352909), Color(0xFF7D631C), Color(0xFFF4ECD7),
    Color(0xFFA57E12), Color(0xFFF6EDD5), Color(0xFF2E2305),
)
private val LimeAccent = accented(
    Color(0xFFC4E689), Color(0xFF23310D), Color(0xFF577425), Color(0xFFE9F1DA),
    Color(0xFF6C9720), Color(0xFFE9F3D8), Color(0xFF1E2A09),
)
private val MintAccent = accented(
    Color(0xFF90DFB8), Color(0xFF0F2E1F), Color(0xFF2B6E4D), Color(0xFFDCEFE6),
    Color(0xFF298E5C), Color(0xFFDAF1E6), Color(0xFF0B281A),
)
private val BrownAccent = accented(
    Color(0xFFD3B49C), Color(0xFF291D14), Color(0xFF644935), Color(0xFFECE5DF),
    Color(0xFF7F5739), Color(0xFFEDE4DE), Color(0xFF231810),
)
private val SlateAccent = accented(
    Color(0xFFABB5C4), Color(0xFF1A1E24), Color(0xFF414B58), Color(0xFFE2E5E9),
    Color(0xFF4B596C), Color(0xFFE2E5E9), Color(0xFF15191E),
)

/** Scaled up from the Material defaults: ten-foot viewing needs bigger text than a phone. */
private val OpenTvTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
)

/** Chakra Petch (SIL Open Font License), for the sci-fi style. Other scripts fall back to the system font. */
private val SciFiFont = FontFamily(
    Font(R.font.chakra_petch_medium, FontWeight.Medium),
    Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
)

private val SciFiTypography = OpenTvTypography.run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = SciFiFont),
        displayMedium = displayMedium.copy(fontFamily = SciFiFont),
        displaySmall = displaySmall.copy(fontFamily = SciFiFont),
        headlineLarge = headlineLarge.copy(fontFamily = SciFiFont),
        headlineMedium = headlineMedium.copy(fontFamily = SciFiFont),
        headlineSmall = headlineSmall.copy(fontFamily = SciFiFont),
        titleLarge = titleLarge.copy(fontFamily = SciFiFont),
        titleMedium = titleMedium.copy(fontFamily = SciFiFont),
        titleSmall = titleSmall.copy(fontFamily = SciFiFont),
        bodyLarge = bodyLarge.copy(fontFamily = SciFiFont),
        bodyMedium = bodyMedium.copy(fontFamily = SciFiFont),
        bodySmall = bodySmall.copy(fontFamily = SciFiFont),
        labelLarge = labelLarge.copy(fontFamily = SciFiFont),
        labelMedium = labelMedium.copy(fontFamily = SciFiFont),
        labelSmall = labelSmall.copy(fontFamily = SciFiFont),
    )
}

/**
 * Material's focus layer is 10% opacity, which is close to invisible on a near-black surface,
 * and a projector or a bright room makes it worse. D-pad focus is the only cue a remote user
 * has, so it gets a much stronger layer. Pressed keeps the default so a click still reads as a
 * distinct step.
 */
@OptIn(ExperimentalMaterial3Api::class)
private val FocusRipple = RippleConfiguration(
    rippleAlpha = RippleAlpha(
        draggedAlpha = 0.16f,
        focusedAlpha = 0.35f,
        hoveredAlpha = 0.08f,
        pressedAlpha = 0.10f,
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenTvTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorTheme: AppSettings.ColorTheme = AppSettings.ColorTheme.BLUE,
    menuStyle: AppSettings.MenuStyle = AppSettings.MenuStyle.FROSTED,
    content: @Composable () -> Unit,
) {
    // Over moving video only light text on a dark tint stays readable, so that style is always dark.
    val dark = darkTheme || menuStyle == AppSettings.MenuStyle.CLEAR
    val solidScheme = when (colorTheme) {
        AppSettings.ColorTheme.BLUE -> if (dark) DarkScheme else LightScheme
        AppSettings.ColorTheme.FOREST -> if (dark) ForestDarkScheme else ForestLightScheme
        AppSettings.ColorTheme.AMBER -> if (dark) AmberDarkScheme else AmberLightScheme
        AppSettings.ColorTheme.ROSE -> if (dark) RoseDarkScheme else RoseLightScheme
        AppSettings.ColorTheme.RED -> if (dark) Red.dark else Red.light
        AppSettings.ColorTheme.YELLOW -> if (dark) Yellow.dark else Yellow.light
        AppSettings.ColorTheme.GREEN -> if (dark) Green.dark else Green.light
        AppSettings.ColorTheme.ORANGE -> if (dark) Orange.dark else Orange.light
        AppSettings.ColorTheme.PURPLE -> if (dark) Purple.dark else Purple.light
        AppSettings.ColorTheme.TEAL -> if (dark) TealAccent.dark else TealAccent.light
        AppSettings.ColorTheme.CYAN -> if (dark) CyanAccent.dark else CyanAccent.light
        AppSettings.ColorTheme.SKY -> if (dark) SkyAccent.dark else SkyAccent.light
        AppSettings.ColorTheme.INDIGO -> if (dark) IndigoAccent.dark else IndigoAccent.light
        AppSettings.ColorTheme.LAVENDER -> if (dark) LavenderAccent.dark else LavenderAccent.light
        AppSettings.ColorTheme.MAGENTA -> if (dark) MagentaAccent.dark else MagentaAccent.light
        AppSettings.ColorTheme.PINK -> if (dark) PinkAccent.dark else PinkAccent.light
        AppSettings.ColorTheme.CORAL -> if (dark) CoralAccent.dark else CoralAccent.light
        AppSettings.ColorTheme.CRIMSON -> if (dark) CrimsonAccent.dark else CrimsonAccent.light
        AppSettings.ColorTheme.GOLD -> if (dark) GoldAccent.dark else GoldAccent.light
        AppSettings.ColorTheme.LIME -> if (dark) LimeAccent.dark else LimeAccent.light
        AppSettings.ColorTheme.MINT -> if (dark) MintAccent.dark else MintAccent.light
        AppSettings.ColorTheme.BROWN -> if (dark) BrownAccent.dark else BrownAccent.light
        AppSettings.ColorTheme.SLATE -> if (dark) SlateAccent.dark else SlateAccent.light
    }
    // The glass style is worked out from the color theme, so all of them get a matching background.
    val glass = remember(solidScheme, dark, menuStyle) {
        if (menuStyle == AppSettings.MenuStyle.SOLID) null else glassPalette(solidScheme.primary, dark, menuStyle)
    }
    val scheme = remember(solidScheme, glass) {
        if (glass != null) glassScheme(solidScheme, glass, dark) else solidScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = if (menuStyle == AppSettings.MenuStyle.SCIFI) SciFiTypography else OpenTvTypography,
    ) {
        CompositionLocalProvider(
            LocalRippleConfiguration provides FocusRipple,
            LocalGlass provides glass,
            content = content,
        )
    }
}
