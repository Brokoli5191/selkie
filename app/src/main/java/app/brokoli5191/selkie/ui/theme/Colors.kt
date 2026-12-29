package app.brokoli5191.selkie.ui.theme

import android.app.UiModeManager
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.color.seedColorScheme
import app.brokoli5191.selkie.color.withContrast
import app.brokoli5191.selkie.color.withPureBlack
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.ColorStyle
import app.brokoli5191.selkie.settings.ContrastLevel
import app.brokoli5191.selkie.settings.SeedColor
import app.brokoli5191.selkie.settings.Settings
import com.kyant.monet.PaletteStyle

/** Behind everything on a screen. */
val ColorScheme.screen: Color
    get() = if (isDark) surface else surfaceContainer

/** Cards and rows that lie on [screen], and dialogs. */
val ColorScheme.card: Color
    get() = if (isDark) surfaceContainerHigh else surfaceContainerLowest

/** A sheet above a [screen]. */
val ColorScheme.sheet: Color
    get() = if (isDark) surfaceContainer else surface

/** Something quiet on a [card] or a [sheet], such as a place where a picture is missing. */
val ColorScheme.inset: Color
    get() = if (isDark) surfaceContainerHighest else surfaceContainerHigh

/**
 * Text on a [card] about something that is off. It is paler than any other text, but it often says
 * why the thing is off, so everybody must be able to read it.
 */
val ColorScheme.off: Color
    get() = onSurfaceVariant.copy(alpha = 0.8f).compositeOver(card)

/**
 * Behind something that is wrong. In the dark, a large area in the red of Material would be louder
 * than everything else on the screen.
 */
val ColorScheme.problem: Color
    get() = if (isDark) errorContainer.copy(alpha = 0.55f).compositeOver(card) else errorContainer

internal val ColorScheme.isDark: Boolean
    get() = onSurface.luminance() > 0.5f

val hasDynamicColor: Boolean
    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** The colors that the user chose, for the light or the dark theme. */
@Composable
internal fun Settings.colors(isDark: Boolean): ColorScheme {
    val context = LocalContext.current
    val isDynamic = this[Appearance.DynamicColor] && hasDynamicColor
    val chosen = this[Appearance.Contrast]
    // Android has put its own contrast into the colors of the wallpaper already.
    val contrast =
        if (chosen == ContrastLevel.System) if (isDynamic) 0f else systemContrast()
        else chosen.value
    val seed = this[Appearance.Seed]
    val style = this[Appearance.Style]
    val isPureBlack = this[Appearance.PureBlack] && isDark
    val base =
        if (isDynamic && hasDynamicColor) {
            // With another wallpaper, Android starts the whole window anew.
            remember(context, isDark) {
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
        } else {
            remember(seed, style, isDark) { selkieColors(isDark, seed, style) }
        }
    return remember(base, contrast, isPureBlack) {
        base.withContrast(contrast, isDark).run { if (isPureBlack) withPureBlack() else this }
    }
}

/** Selkie's own colors. */
fun selkieColors(
    isDark: Boolean,
    seed: SeedColor = Appearance.Seed.default,
    style: ColorStyle = Appearance.Style.default,
): ColorScheme = seedColorScheme(Color(seed.argb), style.palette, isDark)

private val ColorStyle.palette: PaletteStyle
    get() =
        when (this) {
            ColorStyle.Balanced -> PaletteStyle.TonalSpot
            ColorStyle.Muted -> PaletteStyle.Spritz
            ColorStyle.Vivid -> PaletteStyle.Vibrant
            ColorStyle.Playful -> PaletteStyle.FruitSalad
            ColorStyle.Gray -> PaletteStyle.Monochrome
        }

private val ContrastLevel.value: Float
    get() =
        when (this) {
            ContrastLevel.System,
            ContrastLevel.Standard -> 0f
            ContrastLevel.Medium -> 0.5f
            ContrastLevel.High -> 1f
        }

/** What is set in Android, from 0 to 1. Android asks for it since version 14. */
@Composable
private fun systemContrast(): Float {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return 0f
    val context = LocalContext.current
    val modes = remember(context) { context.getSystemService<UiModeManager>() } ?: return 0f
    var contrast by remember(modes) { mutableFloatStateOf(modes.contrast) }
    DisposableEffect(modes) {
        val listener = UiModeManager.ContrastChangeListener { contrast = it }
        modes.addContrastChangeListener(context.mainExecutor, listener)
        onDispose { modes.removeContrastChangeListener(listener) }
    }
    return contrast.coerceAtLeast(0f)
}
