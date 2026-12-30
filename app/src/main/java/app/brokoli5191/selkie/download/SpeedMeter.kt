package app.brokoli5191.selkie.download

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.TimeSource

/**
 * How much arrives in a second, on average over the last few of them.
 *
 * yt-dlp measures that as well, but it begins anew with each part that a website hands out, and
 * YouTube hands out 10 MB at a time. In a fast network, its speed climbs from nothing several times
 * in a second, and the time that is left falls from hours to seconds.
 *
 * @param average the longer it is, the calmer is the speed, and the later it follows the real one
 */
internal class SpeedMeter(
    private val time: TimeSource.WithComparableMarks,
    private val average: Duration,
) {
    private class Moment(val time: ComparableTimeMark, val received: Long)

    private val moments = ArrayDeque<Moment>()
    private var received = 0L
    private var file: String? = null
    private var bytes = 0L

    /**
     * @param bytes how much there is of the [file], with what was there before it went on
     * @return bytes per second, or null as long as it is too early to say
     */
    fun measure(file: String?, bytes: Long): Long? {
        if (file == this.file) received += (bytes - this.bytes).coerceAtLeast(0)
        this.file = file
        this.bytes = bytes
        moments += Moment(time.markNow(), received)
        val now = moments.last()
        // The first one is where the average begins.
        while (moments.size > 1 && now.time - moments[1].time >= average) moments.removeFirst()
        val start = moments.first()
        val duration = now.time - start.time
        if (duration < ENOUGH) return null
        return ((now.received - start.received) / duration.toDouble(DurationUnit.SECONDS)).toLong()
    }

    private companion object {
        val ENOUGH: Duration = 1.seconds
    }
}
