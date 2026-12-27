package app.brokoli5191.selkie.ui.theme

import android.content.Context
import android.provider.Settings.Global
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.MotionDurationScale
import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Settings

/** How much may move. */
enum class Motion(internal val scheme: MotionScheme) {
    /** Springs, also those that swing a little. */
    Full(MotionScheme.expressive()),
    /** Nothing travels or grows. Things fade in and out. */
    Reduced(FadeOnly),
    None(FadeOnly),
}

/** For the few places where a component needs another form without motion. */
val LocalMotion = staticCompositionLocalOf { Motion.Full }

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
