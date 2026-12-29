package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs

/**
 * How things in a list find their new place. When one of them grows, the list gives the others a
 * new place in every frame. They would set out anew each time and stay behind, so that the growing
 * one gets below them. That is why they take a step that is shorter than [step] at once.
 *
 * @param spec for all longer ways, because then something has come, gone or changed its place
 */
internal class GoingAlong(
    private val spec: FiniteAnimationSpec<IntOffset>,
    private val step: Int,
) : FiniteAnimationSpec<IntOffset> {
    override fun <V : AnimationVector> vectorize(
        converter: TwoWayConverter<IntOffset, V>,
    ): VectorizedFiniteAnimationSpec<V> {
        val long = spec.vectorize(converter)
        val short = snap<IntOffset>().vectorize(converter)
        return object : VectorizedFiniteAnimationSpec<V> {
            private fun between(start: V, end: V): VectorizedFiniteAnimationSpec<V> {
                val way = converter.convertFromVector(end) - converter.convertFromVector(start)
                return if (abs(way.x) < step && abs(way.y) < step) short else long
            }

            override fun getValueFromNanos(
                playTimeNanos: Long,
                initialValue: V,
                targetValue: V,
                initialVelocity: V,
            ): V =
                between(initialValue, targetValue)
                    .getValueFromNanos(playTimeNanos, initialValue, targetValue, initialVelocity)

            override fun getVelocityFromNanos(
                playTimeNanos: Long,
                initialValue: V,
                targetValue: V,
                initialVelocity: V,
            ): V =
                between(initialValue, targetValue)
                    .getVelocityFromNanos(playTimeNanos, initialValue, targetValue, initialVelocity)

            override fun getDurationNanos(
                initialValue: V,
                targetValue: V,
                initialVelocity: V,
            ): Long =
                between(initialValue, targetValue)
                    .getDurationNanos(initialValue, targetValue, initialVelocity)
        }
    }
}
