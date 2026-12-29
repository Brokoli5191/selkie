package app.brokoli5191.selkie.color

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.kyant.monet.PaletteStyle
import com.kyant.monet.TonalPalettes
import com.kyant.monet.TonalPalettes.Companion.toTonalPalettes
import io.material.hct.Hct
import kotlin.math.abs

/** The colors of Material Design, made from one color. */
fun seedColorScheme(seed: Color, style: PaletteStyle, isDark: Boolean): ColorScheme {
    val palettes = seed.toTonalPalettes(style)
    return (if (isDark) palettes.dark() else palettes.light()).withFixedColors(palettes)
}

/** The colors of Material Design, made from the five palettes of Android, each given by one color. */
fun paletteColorScheme(
    accent1: Color,
    accent2: Color,
    accent3: Color,
    neutral1: Color,
    neutral2: Color,
    isDark: Boolean,
): ColorScheme {
    val palettes =
        lightColorScheme(
                primary = accent1,
                secondary = accent2,
                tertiary = accent3,
                surface = neutral1,
                surfaceVariant = neutral2,
            )
            .toTonalPalettes()
    return (if (isDark) palettes.dark() else palettes.light()).withFixedColors(palettes)
}

private fun TonalPalettes.light() =
    lightColorScheme(
        primary = accent1(40.0),
        onPrimary = accent1(100.0),
        primaryContainer = accent1(90.0),
        onPrimaryContainer = accent1(30.0),
        inversePrimary = accent1(80.0),
        secondary = accent2(40.0),
        onSecondary = accent2(100.0),
        secondaryContainer = accent2(90.0),
        onSecondaryContainer = accent2(30.0),
        tertiary = accent3(40.0),
        onTertiary = accent3(100.0),
        tertiaryContainer = accent3(90.0),
        onTertiaryContainer = accent3(30.0),
        background = neutral1(98.0),
        onBackground = neutral1(10.0),
        surface = neutral1(98.0),
        onSurface = neutral1(10.0),
        surfaceVariant = neutral2(90.0),
        onSurfaceVariant = neutral2(30.0),
        inverseSurface = neutral1(20.0),
        inverseOnSurface = neutral1(95.0),
        outline = neutral2(50.0),
        outlineVariant = neutral2(80.0),
        surfaceBright = neutral1(98.0),
        surfaceDim = neutral1(87.0),
        surfaceContainerLowest = neutral1(100.0),
        surfaceContainerLow = neutral1(96.0),
        surfaceContainer = neutral1(94.0),
        surfaceContainerHigh = neutral1(92.0),
        surfaceContainerHighest = neutral1(90.0),
    )

private fun TonalPalettes.dark() =
    darkColorScheme(
        primary = accent1(80.0),
        onPrimary = accent1(20.0),
        primaryContainer = accent1(30.0),
        onPrimaryContainer = accent1(90.0),
        inversePrimary = accent1(40.0),
        secondary = accent2(80.0),
        onSecondary = accent2(20.0),
        secondaryContainer = accent2(30.0),
        onSecondaryContainer = accent2(90.0),
        tertiary = accent3(80.0),
        onTertiary = accent3(20.0),
        tertiaryContainer = accent3(30.0),
        onTertiaryContainer = accent3(90.0),
        background = neutral1(6.0),
        onBackground = neutral1(90.0),
        surface = neutral1(6.0),
        onSurface = neutral1(90.0),
        surfaceVariant = neutral2(30.0),
        onSurfaceVariant = neutral2(80.0),
        inverseSurface = neutral1(90.0),
        inverseOnSurface = neutral1(20.0),
        outline = neutral2(60.0),
        outlineVariant = neutral2(30.0),
        surfaceBright = neutral1(24.0),
        surfaceDim = neutral1(6.0),
        surfaceContainerLowest = neutral1(4.0),
        surfaceContainerLow = neutral1(10.0),
        surfaceContainer = neutral1(12.0),
        surfaceContainerHigh = neutral1(17.0),
        surfaceContainerHighest = neutral1(22.0),
    )

private fun ColorScheme.withFixedColors(palettes: TonalPalettes) =
    copy(
        primaryFixed = palettes.accent1(90.0),
        primaryFixedDim = palettes.accent1(80.0),
        onPrimaryFixed = palettes.accent1(10.0),
        onPrimaryFixedVariant = palettes.accent1(30.0),
        secondaryFixed = palettes.accent2(90.0),
        secondaryFixedDim = palettes.accent2(80.0),
        onSecondaryFixed = palettes.accent2(10.0),
        onSecondaryFixedVariant = palettes.accent2(30.0),
        tertiaryFixed = palettes.accent3(90.0),
        tertiaryFixedDim = palettes.accent3(80.0),
        onTertiaryFixed = palettes.accent3(10.0),
        onTertiaryFixedVariant = palettes.accent3(30.0),
    )

/**
 * Moves text, icons, outlines and accents away from the surfaces they are drawn on. The surfaces
 * themselves stay as they are.
 *
 * @param level 0 changes nothing, 0.5 is what Android calls medium contrast, 1 is high contrast
 */
fun ColorScheme.withContrast(level: Float, isDark: Boolean): ColorScheme {
    val share = level.coerceIn(0f, 1f).toDouble()
    if (share == 0.0) return this
    fun Color.toward(tone: Double): Color {
        val hct = Hct.fromInt(toArgb())
        return Color(Hct.from(hct.hue, hct.chroma, hct.tone + (tone - hct.tone) * share).toInt())
    }
    val text = if (isDark) 100.0 else 0.0
    val quietText = if (isDark) 95.0 else 10.0
    val accent = if (isDark) 92.0 else 20.0
    val onAccent = if (isDark) 5.0 else 100.0
    val onContainer = if (isDark) 98.0 else 5.0
    return copy(
        primary = primary.toward(accent),
        onPrimary = onPrimary.toward(onAccent),
        onPrimaryContainer = onPrimaryContainer.toward(onContainer),
        secondary = secondary.toward(accent),
        onSecondary = onSecondary.toward(onAccent),
        onSecondaryContainer = onSecondaryContainer.toward(onContainer),
        tertiary = tertiary.toward(accent),
        onTertiary = onTertiary.toward(onAccent),
        onTertiaryContainer = onTertiaryContainer.toward(onContainer),
        error = error.toward(accent),
        onError = onError.toward(onAccent),
        onErrorContainer = onErrorContainer.toward(onContainer),
        onBackground = onBackground.toward(text),
        onSurface = onSurface.toward(text),
        onSurfaceVariant = onSurfaceVariant.toward(quietText),
        outline = outline.toward(if (isDark) 85.0 else 25.0),
        outlineVariant = outlineVariant.toward(if (isDark) 60.0 else 45.0),
    )
}

/** The same color, but as light as [tone] says, from 0 for black to 100 for white. */
fun Color.withTone(tone: Int): Color {
    val hct = Hct.fromInt(toArgb())
    return Color(Hct.from(hct.hue, hct.chroma, tone.toDouble()).toInt())
}

/** Whether two colors differ only in how light or how strong they are. */
fun Color.isShadeOf(other: Color): Boolean {
    val one = Hct.fromInt(toArgb())
    val two = Hct.fromInt(other.toArgb())
    // Of a gray, nobody can say which color it is.
    if (minOf(one.chroma, two.chroma) < GRAY) return maxOf(one.chroma, two.chroma) < 2 * GRAY
    val distance = abs(one.hue - two.hue)
    return minOf(distance, 360 - distance) < SAME_HUE
}

/** Colors with less chroma look gray. */
private const val GRAY = 6.0

/** In degrees, of 360 around all colors. */
private const val SAME_HUE = 15.0

/** Black behind everything, for screens that turn such pixels off. */
fun ColorScheme.withPureBlack(): ColorScheme =
    copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = surfaceContainerLowest,
        surfaceContainer = surfaceContainerLow,
        surfaceContainerHigh = surfaceContainer,
        surfaceContainerHighest = surfaceContainerHigh,
        surfaceBright = surfaceContainerHighest,
    )
