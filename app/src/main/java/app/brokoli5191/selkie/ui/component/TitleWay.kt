package app.brokoli5191.selkie.ui.component

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.MotionDurationScale
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The way of a title from its large place above a list into the bar at the top. The list pulls it
 * along, so nothing here ever has to be told that it moves.
 *
 * @param isInBar for a title that stands in the bar already while it is large
 */
@Stable
internal class TitleWay(val list: LazyListState, val isInBar: Boolean) {
    /** The space that the list leaves for the large title, which the bar draws and measures. */
    var room by mutableIntStateOf(0)

    var path by mutableStateOf(TitlePath(aside = 0f, up = 0f, size = 1f, length = 1f))

    private val swing = Animatable(0f)

    /** How far the list has moved, as long as that matters to the title. */
    private val moved: Float
        get() =
            if (list.firstVisibleItemIndex > 0) path.length
            else list.firstVisibleItemScrollOffset.toFloat().coerceAtMost(path.length)

    /** 0 at the large place and 1 in the bar. */
    val progress: Float
        get() = moved / path.length

    val aside: Float
        get() = path.asideAt(moved)

    val up: Float
        get() = path.upAt(moved) + swing.value

    val size: Float
        get() = path.sizeAt(moved)

    /** How far something is from the bar that stands directly below the large title. */
    val distanceBelow: Float
        get() = room - moved

    /**
     * Lets the title swing a little when it arrives, by the speed that it has brought along.
     *
     * @param limit for this speed, in pixels per second
     */
    suspend fun swingOnArrival(spring: FiniteAnimationSpec<Float>, limit: Float) = coroutineScope {
        var last = moved
        var time = SystemClock.uptimeMillis()
        snapshotFlow { moved }
            .collect { place ->
                val now = SystemClock.uptimeMillis()
                val isThere = place == 0f || place == path.length
                if (isThere && place != last && now > time) {
                    val speed = (place - last) / (now - time) * 1000 * SWING
                    launch { swing.animateTo(0f, spring, speed.coerceIn(-limit, limit)) }
                }
                last = place
                time = now
            }
    }

    /**
     * How far the list still has to go so that the title does not stop halfway.
     *
     * @param rest how far it would move by itself
     * @return null if that is far enough or if there is no more to see below
     */
    fun distanceToEnd(rest: Float): Float? {
        val end = moved + rest
        val isHalfway = moved < path.length && end > 0f && end < path.length
        return when {
            !isHalfway || !list.canScrollForward -> null
            end < path.length / 2 -> -moved
            else -> path.length - moved
        }
    }

    private companion object {
        const val SWING = 0.15f
    }
}

/**
 * The curve that a title follows on its way into the bar. It does not depend on the time but on the
 * list, all numbers are pixels.
 *
 * @param aside how far it goes to the end of the line, to make room for the arrow
 * @param up how far it goes up
 * @param size what is left of its size at the end
 * @param length how far the list moves in the meantime
 */
internal data class TitlePath(
    val aside: Float,
    val up: Float,
    val size: Float,
    val length: Float,
) {
    fun asideAt(moved: Float): Float = aside * slowingDown(moved / length)

    fun sizeAt(moved: Float): Float = 1f + (size - 1f) * slowingDown(moved / length)

    /** At first the title keeps up with the rows below it, then it slows down until it is there. */
    fun upAt(moved: Float): Float {
        val together = 2 * up - length
        return when {
            together <= 0f -> up * slowingDown(moved / length)
            moved <= together -> moved
            else ->
                together + (up - together) * slowingDown((moved - together) / (length - together))
        }
    }

    private fun slowingDown(part: Float): Float = 1f - (1f - part) * (1f - part)
}

/**
 * Lets a list glide the way it always does, unless its title would stop halfway. Then a spring
 * takes the title to the closer end.
 */
internal class TitleFling(
    private val way: TitleWay,
    private val decay: DecayAnimationSpec<Float>,
    private val spring: FiniteAnimationSpec<Float>,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float =
        withContext(UsualSpeed) {
            val speed = glide(initialVelocity)
            val distance =
                way.distanceToEnd(rest = decay.calculateTargetValue(0f, speed))
                    ?: return@withContext speed
            var last = 0f
            AnimationState(initialValue = 0f, initialVelocity = speed).animateTo(distance, spring) {
                scrollBy(value - last)
                last = value
            }
            // A list only moves by whole pixels, so there can be one left.
            way.distanceToEnd(rest = 0f)?.let { scrollBy(it) }
            0f
        }

    /** @return the speed that is left at the end of the list, or where the title takes over */
    private suspend fun ScrollScope.glide(initialSpeed: Float): Float {
        var speed = initialSpeed
        // Slower than this, the calculation has no result.
        if (abs(initialSpeed) <= 1f) return speed
        var last = 0f
        AnimationState(initialValue = 0f, initialVelocity = initialSpeed).animateDecay(decay) {
            val step = value - last
            val taken = scrollBy(step)
            last = value
            speed = velocity
            val isAtEdge = abs(step - taken) > 0.5f
            if (isAtEdge || way.distanceToEnd(decay.calculateTargetValue(0f, speed)) != null) {
                cancelAnimation()
            }
        }
        return speed
    }

    /** A list glides after the finger also where animations are off, or it would jump. */
    private object UsualSpeed : MotionDurationScale {
        override val scaleFactor = 1f
    }
}
