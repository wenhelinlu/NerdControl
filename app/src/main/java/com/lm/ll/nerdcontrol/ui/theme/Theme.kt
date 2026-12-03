package com.lm.ll.nerdcontrol.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColors = darkColorScheme(
    primary = GreenPrimaryDark,
    onPrimary = Ink900,
    primaryContainer = GreenContainerDark,
    onPrimaryContainer = GreenContainer,
    secondary = AmberSecondaryDark,
    onSecondary = Ink900,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = AmberContainer,
    tertiary = InkBlueDark,
    background = SurfaceDark,
    onBackground = Ink100,
    surface = SurfaceDark,
    onSurface = Ink100,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = Ink300,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    outline = Ink600,
    error = ErrorRedDark,
)

private val LightColors = lightColorScheme(
    primary = GreenPrimary,
    onPrimary = White,
    primaryContainer = GreenContainer,
    onPrimaryContainer = Ink900,
    secondary = AmberSecondary,
    onSecondary = White,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberSecondary,
    tertiary = InkBlue,
    background = SurfaceLight,
    onBackground = Ink800,
    surface = SurfaceLight,
    onSurface = Ink800,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = Ink600,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    outline = Ink400,
    error = ErrorRed,
)

/**
 * Which colour source the UI draws from.
 *
 * [Brand] is the hand-picked green/amber palette in Color.kt. [Monet] asks the
 * platform for the Material You wallpaper palette, so the app picks up whatever
 * colours the user's wallpaper and system accent produce.
 */
enum class Palette(val tag: String) {
    Brand("brand"),
    Monet("monet"),
    ;

    companion object {
        fun fromTag(tag: String?): Palette = entries.firstOrNull { it.tag == tag } ?: Monet
    }
}

/**
 * Semantic colours that are not part of Material's [ColorScheme]: an online VPS
 * is not "primary", and an offline one is not necessarily an "error".
 *
 * Brand keeps its own greens so the pill reads the same as it always has; Monet
 * derives the failure states from the wallpaper scheme, because a fixed red pill
 * can clash with (or vanish into) a surface the user's wallpaper produced.
 *
 * "Online" is the exception: it is the same green under both palettes. Green is
 * the whole point of the reading — an online VPS said "running" with a dot in
 * the user's wallpaper accent (blue, purple, orange…) looked like an arbitrary
 * decoration, or worse, like a warning. A pill tinted by the scheme is fine;
 * the dot that carries the meaning is not the place to show off the palette.
 *
 * The pill paints its label in this colour too, so each value is the darker or
 * lighter of the pair below depending on the theme it is drawn on.
 */
data class StatusColors(
    val online: Color,
    val offline: Color,
    val unknown: Color,
)

/** The status colours for the active palette. */
val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(StatusOnline, StatusOffline, StatusUnknown)
}

private fun ColorScheme.toStatusColors(dark: Boolean) = StatusColors(
    // Fixed green, not `primary`: see the note on [StatusColors.online].
    online = if (dark) StatusOnlineDark else StatusOnline,
    offline = error,
    unknown = outline,
)

private fun brandStatusColors(dark: Boolean) = StatusColors(
    online = if (dark) StatusOnlineDark else StatusOnline,
    offline = StatusOffline,
    unknown = StatusUnknown,
)

/**
 * The colour scheme for [palette] at the given [dark] state, without applying it.
 *
 * The settings screen calls this twice to render live previews of both palettes
 * side by side, so whatever it paints is exactly what the app will use.
 */
@Composable
fun paletteScheme(palette: Palette, dark: Boolean): ColorScheme {
    val context = LocalContext.current
    return remember(palette, dark) {
        when {
            palette == Palette.Monet ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> DarkColors
            else -> LightColors
        }
    }
}

/**
 * App theme. [darkTheme] is driven by the user's setting (system/light/dark)
 * rather than by the platform directly, so the settings screen can override it.
 *
 * Monet is applied for [Palette.Monet]; no SDK guard is needed because the app
 * requires Android 12 (minSdk 31), where dynamic colour always exists.
 */
@Composable
fun NerdControlTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: Palette = Palette.Monet,
    content: @Composable () -> Unit,
) {
    val colorScheme = paletteScheme(palette, darkTheme)
    val statusColors = when (palette) {
        Palette.Monet -> colorScheme.toStatusColors(darkTheme)
        Palette.Brand -> brandStatusColors(darkTheme)
    }
    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
