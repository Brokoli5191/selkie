package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.EaseInOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.util.lerp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import kotlinx.coroutines.flow.first

/**
 * Follows a [share] at a steady pace. yt-dlp only says about once a second how much is there, and a
 * bar that hurries to each of these places stands still in between.
 *
 * @param share null while nobody knows it
 */
@Composable
internal fun gliding(share: Float?): FloatState {
    val shown = remember { mutableFloatStateOf(share ?: 0f) }
    val goal by rememberUpdatedState(share)
    val moves = LocalMotion.current == Motion.Full
    LaunchedEffect(shown, moves) {
        var glide: Glide? = null
        while (true) {
            val next = snapshotFlow { goal }.first { it != null && it != glide?.goal } ?: continue
            val current = glide
            if (current == null || !moves) {
                // Nobody has seen another place yet.
                glide = Glide(next)
                shown.floatValue = next
                continue
            }
            // Not in the time of the animations, because Android can be told to hurry them.
            do {
                withFrameMillis { shown.floatValue = current.move(it, goal ?: current.goal) }
            } while (!current.isAtRest)
        }
    }
    return shown
}

/** Something on its way to a [goal] that moves on itself, step by step. Times are milliseconds. */
internal class Glide(start: Float) {
    var goal = start
        private set

    val isAtRest: Boolean
        get() = place == goal

    private var place = start
    private var from = start
    private var since = 0L
    private var last = 0L
    private var needed = 0f

    private var lastStep: Long? = null
    private var usualStep = 1_000f

    /** @return where it is at this [time] */
    fun move(time: Long, goal: Float): Float {
        if (goal != this.goal) {
            // A frame can come late. If it moves already, no time gets lost with that.
            since = if (isAtRest) time else last
            this.goal = goal
            from = place
            needed = if (goal < place) BACK_MILLIS else stepAt(time) * RESERVE
        }
        last = time
        if (!isAtRest) {
            val way = ((time - since) / needed).coerceIn(0f, 1f)
            place = lerp(from, goal, if (goal < from) EaseInOut.transform(way) else way)
        }
        return place
    }

    /** How long a step usually takes, as far as somebody can tell by now. */
    private fun stepAt(time: Long): Float {
        lastStep?.let {
            usualStep = lerp(usualStep, (time - it).coerceIn(50, 3_000).toFloat(), 0.4f)
        }
        lastStep = time
        return usualStep
    }

    private companion object {
        /** The next step can be a little late, and nothing shall stop for it. */
        const val RESERVE = 1.3f

        /** If something begins anew. */
        const val BACK_MILLIS = 500f
    }
}
