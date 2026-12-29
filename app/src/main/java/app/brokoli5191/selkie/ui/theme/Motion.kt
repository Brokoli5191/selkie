package app.brokoli5191.selkie.ui.theme

import android.content.Context
import android.provider.Settings.Global
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.MotionDurationScale
import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Settings

/**
 * How much may move. The [scheme] has a curve for everything that comes, goes, unfolds or fades.
 * Two kinds of movements are different from that and have one of their own here.
 */
enum class Motion(internal val scheme: MotionScheme) {
    Full(Curves),
    /** Nothing travels or grows. Things fade in and out. */
    Reduced(FadeOnly),
    None(FadeOnly);

    /** For what stays in view and moves aside or gets another size. It also begins gently. */
    fun <T> rearranging(): FiniteAnimationSpec<T> =
        if (this == Full) tween(durationMillis = 280, easing = EaseInOut) else snap()

    /**
     * For what jumps up and swings a little, for example a check mark. Whoever only wants to get
     * somewhere does not do that.
     *
     * @param stiffness less of it for something large, which is slower
     */
    fun <T> jumping(stiffness: Float = 800f): FiniteAnimationSpec<T> =
        if (this == Full) spring(dampingRatio = 0.6f, stiffness) else snap()
}

/** For the few places where a component needs another form without motion. */
val LocalMotion = staticCompositionLocalOf { Motion.Full }

/**
 * For whatever Selkie moves by itself. The theme has the same ones for Material, but there all that
 * fades is over at once while the colors change.
 */
internal val curves: MotionScheme
    @Composable @ReadOnlyComposable get() = LocalMotion.current.scheme

private object FadeOnly : MotionScheme {
    private val standard = MotionScheme.standard()

    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = standard.defaultEffectsSpec()

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = standard.fastEffectsSpec()

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = standard.slowEffectsSpec()
}

/** @param systemScale what Android multiplies the duration of animations with, 0 to skip them */
internal fun motion(level: AnimationLevel, systemScale: Float): Motion =
    when (level) {
        AnimationLevel.System -> if (systemScale == 0f) Motion.None else Motion.Full
        AnimationLevel.Full -> Motion.Full
        AnimationLevel.Reduced -> if (systemScale == 0f) Motion.None else Motion.Reduced
        AnimationLevel.Off -> Motion.None
    }

/**
 * The speed of everything that Compose animates, also inside of components that know nothing of our
 * settings. It has to be in the coroutine context of a window.
 */
internal class MotionSpeed(private val settings: Settings, private val systemScale: () -> Float) :
    MotionDurationScale {
    override val scaleFactor: Float
        get() {
            val scale = systemScale()
            return when (settings[Appearance.Animations]) {
                AnimationLevel.System,
                AnimationLevel.Reduced -> scale
                AnimationLevel.Full -> if (scale == 0f) 1f else scale
                AnimationLevel.Off -> 0f
            }
        }
}

internal fun Context.readAnimationScale(): Float =
    Global.getFloat(contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f)
