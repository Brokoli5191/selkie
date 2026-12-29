package app.brokoli5191.selkie.update

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * How long it takes at least to look for something new if somebody wants to know that. Most answers
 * are there at once, and the page would only flicker and not say that Selkie has really looked.
 */
internal val LookingTime = 900.milliseconds

/** Does [work] that takes [least] of all this time, also if it fails. */
internal suspend fun <T> lasting(least: Duration, work: suspend () -> T): T = coroutineScope {
    val rest = launch { delay(least) }
    try {
        work()
    } finally {
        rest.join()
    }
}
