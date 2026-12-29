package app.brokoli5191.selkie.ui.theme

import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.VectorizedSpringSpec
import androidx.compose.animation.core.VectorizedTweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.material3.MotionScheme
import kotlin.math.abs

/**
 * How everything moves, also what comes from Material. Something that comes or goes is quick at
 * first and settles gently, and nothing ever slides past its place and back again.
 */
internal object Curves : MotionScheme {
    /** Small things: the thumb of a switch, corners, digits. */
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = SlowingDown(200)

    /** Rows, cards and whatever unfolds. */
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = SlowingDown(260)

    /** Pages and sheets. */
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = SlowingDown(PAGE_MILLIS)

    /** What fades out makes way for something else. */
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = tween(110, easing = LinearEasing)

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = tween(180, easing = EaseOut)

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = tween(300, easing = EaseInOut)

    /** For a whole window. What has less to go needs less time. */
    const val PAGE_MILLIS = 350
}

/**
 * [EaseOut], also for something that is moving already, for example because a finger has let go of
 * it. That goes on as fast as it was, and what has to turn around brakes first.
 */
internal class SlowingDown<T>(private val millis: Int) : FiniteAnimationSpec<T> {
    override fun <V : AnimationVector> vectorize(
        converter: TwoWayConverter<T, V>,
    ): VectorizedFiniteAnimationSpec<V> = SlowingDownVectors(millis)

    override fun equals(other: Any?) = other is SlowingDown<*> && other.millis == millis

    override fun hashCode() = millis
}

private class SlowingDownVectors<V : AnimationVector>(private val millis: Int) :
    VectorizedFiniteAnimationSpec<V> {
    private val fromRest = VectorizedTweenSpec<V>(millis, easing = EaseOut)

    // Each frame asks for the same way and the same pace.
    private var way = 0f
    private var pace = 0f
    private var curve: VectorizedFiniteAnimationSpec<V> = fromRest

    private fun curve(start: V, end: V, speed: V): VectorizedFiniteAnimationSpec<V> {
        // What moves in several directions at once never comes from a finger.
        if (start !is AnimationVector1D || end !is AnimationVector1D) return fromRest
        val way = end.value - start.value
        val pace = (speed as AnimationVector1D).value
        if (way != this.way || pace != this.pace) {
            this.way = way
            this.pace = pace
            curve = choose(way, pace)
        }
        return curve
    }

    private fun choose(way: Float, pace: Float): VectorizedFiniteAnimationSpec<V> {
        val millisLikeBefore = 1000 * way / pace * STEEPNESS
        return when {
            way == 0f || pace == 0f || millisLikeBefore >= millis -> fromRest
            millisLikeBefore < 0 -> turningAround(way)
            else ->
                VectorizedTweenSpec(
                    durationMillis = millisLikeBefore.toInt().coerceAtLeast(LEAST_MILLIS),
                    easing = EaseOut,
                )
        }
    }

    /** Goes on in the old direction only for as long as it brakes, and does not swing. */
    @Suppress("UNCHECKED_CAST") // Only for numbers, see above.
    private fun turningAround(way: Float) =
        VectorizedSpringSpec(
            stiffness = 500f,
            visibilityThreshold = AnimationVector1D(abs(way) / 1000) as V,
        )

    override fun getValueFromNanos(
        playTimeNanos: Long,
        initialValue: V,
        targetValue: V,
        initialVelocity: V,
    ): V =
        curve(initialValue, targetValue, initialVelocity)
            .getValueFromNanos(playTimeNanos, initialValue, targetValue, initialVelocity)

    override fun getVelocityFromNanos(
        playTimeNanos: Long,
        initialValue: V,
        targetValue: V,
        initialVelocity: V,
    ): V =
        curve(initialValue, targetValue, initialVelocity)
            .getVelocityFromNanos(playTimeNanos, initialValue, targetValue, initialVelocity)

    override fun getDurationNanos(initialValue: V, targetValue: V, initialVelocity: V): Long =
        curve(initialValue, targetValue, initialVelocity)
            .getDurationNanos(initialValue, targetValue, initialVelocity)

    private companion object {
        /** How much faster than on average [EaseOut] is at its beginning. */
        const val STEEPNESS = 1 / 0.58f

        /** Even after the fastest finger, somebody should see where something goes. */
        const val LEAST_MILLIS = 100
    }
}
