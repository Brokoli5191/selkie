package app.brokoli5191.selkie.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Lets the old colors turn into the new ones. They change everywhere at once, and without this it
 * would be like a flash.
 *
 * Each color changes where it is. A picture of the old page above the new one would need less time
 * for each frame, but whatever moves in the meantime would be seen twice.
 *
 * @param wanted those that the user has chosen. The same ones have to be the same object.
 * @param content is composed again for every step. What moves by itself in there has to follow the
 *   scheme that it gets.
 */
@Composable
internal fun FadingColors(
    wanted: ColorScheme,
    motion: Motion,
    content: @Composable (ColorScheme, MotionScheme) -> Unit,
) {
    var shown by remember { mutableStateOf(wanted) }
    val scheme = remember(motion) { TogetherWithTheRest(motion.scheme) }
    LaunchedEffect(wanted, scheme) {
        val start = shown
        if (wanted === start) return@LaunchedEffect
        scheme.changeAtOnce {
            if (motion != Motion.None) {
                animate(0f, 1f, animationSpec = Curves.slowEffectsSpec()) { share, _ ->
                    shown = start.mixedWith(wanted, share)
                }
            }
            shown = wanted
            // What Material fades by itself is always one frame behind.
            withFrameNanos {}
        }
    }
    content(shown, scheme)
}

/**
 * Some parts of Material fade into new colors by themselves, each time anew for every step on the
 * way there. They would still be bright when all around them is dark already.
 */
private class TogetherWithTheRest(private val scheme: MotionScheme) : MotionScheme by scheme {
    // No state, because nothing has to be composed again when this is over.
    private var isChanging = false

    suspend fun changeAtOnce(change: suspend () -> Unit) {
        isChanging = true
        try {
            change()
        } finally {
            isChanging = false
        }
    }

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
        if (isChanging) snap() else scheme.defaultEffectsSpec()

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
        if (isChanging) snap() else scheme.fastEffectsSpec()

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> =
        if (isChanging) snap() else scheme.slowEffectsSpec()
}

/**
 * From light to dark, letters and what lies behind them would have the same gray halfway. So the
 * letters turn over in the short time in which that is neither light nor dark.
 *
 * @param share how much there is of the [other] one in it, from 0 to 1
 */
internal fun ColorScheme.mixedWith(other: ColorScheme, share: Float): ColorScheme {
    val ofSigns = if (isDark == other.isDark) share else turnedOver(share)
    fun mix(mine: Color, others: Color) = lerp(mine, others, share)
    fun mixSigns(mine: Color, others: Color) = lerp(mine, others, ofSigns)
    return copy(
        primary = mix(primary, other.primary),
        onPrimary = mixSigns(onPrimary, other.onPrimary),
        primaryContainer = mix(primaryContainer, other.primaryContainer),
        onPrimaryContainer = mixSigns(onPrimaryContainer, other.onPrimaryContainer),
        inversePrimary = mix(inversePrimary, other.inversePrimary),
        secondary = mix(secondary, other.secondary),
        onSecondary = mixSigns(onSecondary, other.onSecondary),
        secondaryContainer = mix(secondaryContainer, other.secondaryContainer),
        onSecondaryContainer = mixSigns(onSecondaryContainer, other.onSecondaryContainer),
        tertiary = mix(tertiary, other.tertiary),
        onTertiary = mixSigns(onTertiary, other.onTertiary),
        tertiaryContainer = mix(tertiaryContainer, other.tertiaryContainer),
        onTertiaryContainer = mixSigns(onTertiaryContainer, other.onTertiaryContainer),
        background = mix(background, other.background),
        onBackground = mixSigns(onBackground, other.onBackground),
        surface = mix(surface, other.surface),
        onSurface = mixSigns(onSurface, other.onSurface),
        surfaceVariant = mix(surfaceVariant, other.surfaceVariant),
        onSurfaceVariant = mixSigns(onSurfaceVariant, other.onSurfaceVariant),
        surfaceTint = mix(surfaceTint, other.surfaceTint),
        inverseSurface = mix(inverseSurface, other.inverseSurface),
        inverseOnSurface = mixSigns(inverseOnSurface, other.inverseOnSurface),
        error = mix(error, other.error),
        onError = mixSigns(onError, other.onError),
        errorContainer = mix(errorContainer, other.errorContainer),
        onErrorContainer = mixSigns(onErrorContainer, other.onErrorContainer),
        outline = mix(outline, other.outline),
        outlineVariant = mix(outlineVariant, other.outlineVariant),
        scrim = mix(scrim, other.scrim),
        surfaceBright = mix(surfaceBright, other.surfaceBright),
        surfaceDim = mix(surfaceDim, other.surfaceDim),
        surfaceContainer = mix(surfaceContainer, other.surfaceContainer),
        surfaceContainerHigh = mix(surfaceContainerHigh, other.surfaceContainerHigh),
        surfaceContainerHighest = mix(surfaceContainerHighest, other.surfaceContainerHighest),
        surfaceContainerLow = mix(surfaceContainerLow, other.surfaceContainerLow),
        surfaceContainerLowest = mix(surfaceContainerLowest, other.surfaceContainerLowest),
        primaryFixed = mix(primaryFixed, other.primaryFixed),
        primaryFixedDim = mix(primaryFixedDim, other.primaryFixedDim),
        onPrimaryFixed = mixSigns(onPrimaryFixed, other.onPrimaryFixed),
        onPrimaryFixedVariant = mixSigns(onPrimaryFixedVariant, other.onPrimaryFixedVariant),
        secondaryFixed = mix(secondaryFixed, other.secondaryFixed),
        secondaryFixedDim = mix(secondaryFixedDim, other.secondaryFixedDim),
        onSecondaryFixed = mixSigns(onSecondaryFixed, other.onSecondaryFixed),
        onSecondaryFixedVariant = mixSigns(onSecondaryFixedVariant, other.onSecondaryFixedVariant),
        tertiaryFixed = mix(tertiaryFixed, other.tertiaryFixed),
        tertiaryFixedDim = mix(tertiaryFixedDim, other.tertiaryFixedDim),
        onTertiaryFixed = mixSigns(onTertiaryFixed, other.onTertiaryFixed),
        onTertiaryFixedVariant = mixSigns(onTertiaryFixedVariant, other.onTertiaryFixedVariant),
    )
}

private fun turnedOver(share: Float): Float = ((share - 0.5f) / TURN + 0.5f).coerceIn(0f, 1f)

/** Which part of the whole time it takes. */
private const val TURN = 0.3f

/**
 * The colors that the theme has, or that it is about to have. It is for whatever makes others from
 * them, because that would take too long for every step on the way there. See [turnedInto].
 */
internal val nextColors: ColorScheme
    @Composable @ReadOnlyComposable get() = LocalNextColors.current ?: MaterialTheme.colorScheme

internal val LocalNextColors = staticCompositionLocalOf<ColorScheme?> { null }

/**
 * Turns into another [target] at the same time as the colors around it.
 *
 * @param target made from the [nextColors]
 * @param mix what lies between two of them
 */
@Composable
internal fun <T> turnedInto(
    target: T,
    spec: FiniteAnimationSpec<Float> = Curves.slowEffectsSpec(),
    mix: (T, T, Float) -> T,
): State<T> {
    val shown = remember { mutableStateOf(target) }
    val fades = LocalMotion.current != Motion.None
    LaunchedEffect(target) {
        val start = shown.value
        if (start == target) return@LaunchedEffect
        if (fades) {
            animate(0f, 1f, animationSpec = spec) { share, _ ->
                shown.value = mix(start, target, share)
            }
        }
        shown.value = target
    }
    return shown
}

/**
 * One of two colors of the theme. It goes from one to the other when something changes, and with
 * both of them when the theme does.
 */
@Composable
internal fun fadingColor(isOn: Boolean, on: Color, off: Color): Color {
    val share by animateFloatAsState(if (isOn) 1f else 0f, curves.defaultEffectsSpec())
    return between(off, on, share)
}

/** Like [lerp], but at both ends it is exactly the color that stands there. */
internal fun between(start: Color, end: Color, share: Float): Color =
    when (share) {
        0f -> start
        1f -> end
        else -> lerp(start, end, share)
    }
