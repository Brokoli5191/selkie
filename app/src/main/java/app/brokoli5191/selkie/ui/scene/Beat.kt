package app.brokoli5191.selkie.ui.scene

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What time it is in a picture, in seconds. */
@Stable
internal class Clock {
    /** Since the picture began to move, and 0 as long as it stands still. */
    var running by mutableFloatStateOf(0f)
        private set

    /** Since the last tap on the picture. */
    var sinceTap = Float.POSITIVE_INFINITY
        private set

    /** Since the first one of several taps that came soon after each other. */
    var sinceWaking = Float.POSITIVE_INFINITY
        private set

    val isTapped: Boolean
        get() = sinceTap.isFinite()

    fun goOn(seconds: Float) {
        sinceTap += seconds
        sinceWaking += seconds
        running += seconds
    }

    fun tap() {
        if (sinceTap > UNTIL_CALM) sinceWaking = 0f
        sinceTap = 0f
    }

    private companion object {
        /** Until all is as if nobody had tapped anything. */
        const val UNTIL_CALM = 5f
    }
}

/**
 * How something swings to and fro.
 *
 * @param period how long that takes once
 * @param lag how much later it is than others with the same period, as a part of it. What hangs on
 *   something follows it.
 * @param turns how often it swings before it rests, or null if it never does. A tap on the picture
 *   sets it going as well.
 * @param every how long it takes until those who rest begin again
 */
internal data class Beat(
    val period: Float,
    val lag: Float = 0f,
    val turns: Int? = null,
    val every: Float = 0f,
) {
    /** Where it is, from -1 to 1. It begins at 0 and sets out gently. */
    fun at(clock: Clock): Float {
        val force =
            if (turns == null) smooth(clock.running / SETTING_OUT)
            else max(forceAfter(clock.running % every, turns), forceAfter(clock.sinceTap, turns))
        return force * sin(2 * PI.toFloat() * (clock.running / period - lag))
    }

    /** The first swing grows, and the last one dies away. */
    private fun forceAfter(seconds: Float, turns: Int): Float =
        smooth(min(seconds / period / 0.6f, turns - seconds / period))
}

/** How much air is in somebody, from 0 to 1. It takes longer to breathe out than in. */
internal fun breath(seconds: Float, period: Float): Float {
    val share = seconds / period % 1f
    return if (share < 0.4f) smooth(share / 0.4f) else 1f - smooth((share - 0.4f) / 0.5f)
}

/** The time for something that goes on and on. It is slower at first, until it is in motion. */
internal fun setOut(seconds: Float): Float =
    if (seconds < SETTING_OUT) seconds * seconds / (2 * SETTING_OUT) else seconds - SETTING_OUT / 2

/** From 0 to 1, slowly at the beginning and at the end. */
internal fun smooth(share: Float): Float {
    val x = share.coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

/** Until a picture that has stood still is in motion. */
private const val SETTING_OUT = 1.5f
