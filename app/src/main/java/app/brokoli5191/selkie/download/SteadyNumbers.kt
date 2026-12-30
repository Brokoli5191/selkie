package app.brokoli5191.selkie.download

import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Speed, time left and size in a way that somebody can read while they change. All of them are
 * rounded. They stay as they are until they are clearly wrong, and then they change together, but
 * never sooner than after three seconds.
 */
internal class SteadyNumbers(private val time: TimeSource = TimeSource.Monotonic) {
    private data class Numbers(
        val speed: Long? = null,
        val secondsLeft: Int? = null,
        val recorded: Long? = null,
    ) {
        fun orElse(next: Numbers) =
            Numbers(speed ?: next.speed, secondsLeft ?: next.secondsLeft, recorded ?: next.recorded)
    }

    private var shown = Numbers()
    private var lastChange: TimeMark? = null

    /** A recording says from two sides how it is going. */
    @Synchronized
    fun steady(progress: Progress): Progress {
        if (progress.stage != Progress.Stage.Downloading) {
            shown = Numbers()
            return progress
        }
        val next =
            Numbers(
                speed = progress.bytesPerSecond?.let { speedAfter(shown.speed, it) },
                secondsLeft = progress.secondsLeft?.let { timeAfter(shown.secondsLeft, it) },
                recorded = progress.bytesRecorded,
            )
        val canChange = lastChange?.let { it.elapsedNow() >= PAUSE } ?: true
        // What was not there yet does not wait, because nobody is reading it.
        val numbers = if (canChange) next else shown.orElse(next)
        if (numbers != shown) lastChange = time.markNow()
        shown = numbers
        return progress.copy(
            bytesPerSecond = numbers.speed,
            secondsLeft = numbers.secondsLeft,
            bytesRecorded = numbers.recorded,
        )
    }

    /** The same if nothing arrives any more. Then the last numbers are not true any longer. */
    @Synchronized
    fun stalled(progress: Progress): Progress {
        if (progress.bytesPerSecond == null) return progress
        shown = Numbers(speed = 0, recorded = shown.recorded)
        lastChange = time.markNow()
        return progress.copy(bytesPerSecond = 0, secondsLeft = null)
    }

    private fun speedAfter(shown: Long?, next: Long): Long =
        if (shown != null && abs(next - shown) <= shown / 10) shown else next.roundedSpeed()

    private fun timeAfter(shown: Int?, estimate: Int): Int {
        val next = estimate.coerceAtMost(LONGEST)
        val rounded = roundedTimeLeft(next)
        // Whoever waits sees it getting less. It only gets more if there is no way around it.
        val isAboutTheSame = shown != null && rounded > shown && next <= shown * 5 / 4 + 5
        return if (isAboutTheSame) shown else rounded
    }

    private companion object {
        val PAUSE: Duration = 3.seconds

        /** Nobody gets to read more than a day anyway. */
        const val LONGEST = 7 * 24 * 60 * 60
    }
}

/** Two digits, for example 14 MB or 840 kB. The others are never the same twice. */
internal fun Long.roundedSpeed(): Long {
    var unit = 1L
    while (this / unit >= 100) unit *= 10
    return (this + unit / 2) / unit * unit
}

/**
 * In steps of five seconds, one minute or five minutes. The last seconds are rounded up, because
 * nobody minds if it is over sooner, and nothing is over before it is.
 */
internal fun roundedTimeLeft(seconds: Int): Int =
    when {
        seconds <= 55 -> (seconds + 4).coerceAtLeast(5) / 5 * 5
        seconds < 60 * 60 -> ((seconds + 30) / 60).coerceAtLeast(1) * 60
        else -> (seconds + 150) / 300 * 300
    }
