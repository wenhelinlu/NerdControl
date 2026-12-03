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
 * None of the three follows the palette. "Online" was the first to stop: green
 * is the whole point of the reading, and an online VPS "running" with a dot in
 * the user's wallpaper accent (blue, purple, orange…) looked like an arbitrary
 * decoration, or worse, like a warning.
 *
 * "Offline" and "unknown" used to come from the scheme — `error` and `outline`.
 * Those are a fill and a hairline; the pill also paints its label in the same
 * colour, and as text they read 2.0:1 (dark `error`) and 3.3:1 (light
 * `outline`). Fixing that in place would have meant second-guessing the
 * wallpaper's own colours, so they now use fixed values too. What the palette
 * really needs to control is the surface around the pill, and it still does.
 *
 * Every value is a text colour, because the pill writes its label in the same
 * colour it paints the dot. That is why each state has a light and a dark
 * variant rather than one mid-tone: the values have to clear 4.5:1 against the
 * tinted pill background, and one value cannot do that on both cards.
 */
data class StatusColors(
    val online: Color,
    val offline: Color,
    val unknown: Color,
)

/** The status colours for the active theme; the palette does not change them. */
val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(StatusOnline, StatusOffline, StatusUnknown)
}

/**
 * The status colours for [dark], independent of the palette — see the note on
 * [StatusColors] for why none of the three follows the wallpaper.
 */
private fun statusColorsFor(dark: Boolean) = StatusColors(
    online = if (dark) StatusOnlineDark else StatusOnline,
    offline = if (dark) StatusOfflineDark else StatusOffline,
    unknown = if (dark) StatusUnknownDark else StatusUnknown,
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
    val statusColors = statusColorsFor(darkTheme)
    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
