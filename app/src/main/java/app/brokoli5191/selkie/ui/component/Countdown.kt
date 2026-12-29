package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * The seconds that are left as somebody expects them, with each second one less. An estimate goes
 * up and down with the speed of the network. It only makes these seconds a little shorter or
 * longer, unless it is far away from them.
 *
 * @param estimate null while nobody can say
 * @param news is another one whenever somebody has looked how much is left. Without any news, there
 *   is no reason to go on.
 */
@Composable
internal fun countingDown(estimate: Int?, news: Any?): Int? {
    val countdown = remember { Countdown() }
    countdown.hear(estimate, news)
    LaunchedEffect(countdown) {
        while (true) {
            // In a test, there is no end to wait for.
            withInfiniteAnimationFrameMillis {}
            delay(countdown.second)
            countdown.tick()
        }
    }
    return countdown.shown
}

internal class Countdown {
    var shown by mutableStateOf<Int?>(null)
        private set

    /** How many milliseconds the next second has. */
    val second: Long
        get() {
            val behind = (estimate ?: 0) - (shown ?: 0)
            return if (behind < 0) 800 else if (behind > 0) 1_250 else 1_000
        }

    private var estimate: Int? = null
    private var news: Any? = null
    private var silence = 0

    fun hear(estimate: Int?, news: Any?) {
        if (news == this.news) return
        this.news = news
        this.estimate = estimate
        silence = 0
        val before = shown
        val isFar =
            before == null || estimate == null || abs(estimate - before) > maxOf(2, before / 10)
        if (isFar) shown = estimate
    }

    fun tick() {
        val left = shown ?: return
        val expected = estimate ?: return
        // It stands still a little later than what it counts.
        if (++silence > 2) return
        estimate = (expected - 1).coerceAtLeast(0)
        // Nothing is over before somebody says so.
        shown = (left - 1).coerceAtLeast(minOf(1, expected))
    }
}
