package app.brokoli5191.selkie.download

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Assert.assertEquals
import org.junit.Test

class SteadyNumbersTest {
    private val time = TestTimeSource()
    private val numbers = SteadyNumbers(time)

    /** What somebody sees of each speed if there are [pause] seconds between them. */
    private fun speeds(vararg speeds: Long?, pause: Int = 3) = speeds.map {
        time += pause.seconds
        numbers.steady(Progress(fraction = 0.5f, bytesPerSecond = it)).bytesPerSecond
    }

    private fun timesLeft(vararg seconds: Int?, pause: Int = 3) = seconds.map {
        time += pause.seconds
        numbers.steady(Progress(fraction = 0.5f, secondsLeft = it)).secondsLeft
    }

    @Test
    fun `the speed only changes if it is clearly different`() {
        val shown = speeds(14_234_567, 14_900_000, 13_100_000, 15_300_000, 16_800_000, 16_000_000)

        assertEquals(listOf<Long?>(M(14), M(14), M(14), M(14), M(17), M(17)), shown)
    }

    @Test
    fun `nothing changes sooner than after three seconds`() {
        assertEquals(
            listOf<Long?>(M(2), M(2), M(2), M(5), M(5), M(5), M(8)),
            speeds(M(2), M(3), M(4), M(5), M(6), M(7), M(8), pause = 1),
        )
    }

    @Test
    fun `speed and time change at the same moment`() {
        fun shown(speed: Long, seconds: Int): Pair<Long?, Int?> {
            val progress = Progress(bytesPerSecond = speed, secondsLeft = seconds)
            return numbers.steady(progress).run { bytesPerSecond to secondsLeft }
        }

        assertEquals(M(4) to 40, shown(M(4), 40))
        time += 3.seconds
        assertEquals(M(4) to 35, shown(M(4), 35))
        time += 2.seconds
        assertEquals("One of them has just changed", M(4) to 35, shown(M(8), 17))
        time += 1.seconds
        assertEquals(M(8) to 20, shown(M(8), 16))
    }

    @Test
    fun `the time left goes down in steps`() {
        assertEquals(
            listOf<Int?>(180, 120, 60, 60, 55, 55, 50, 10, 5, 5),
            timesLeft(200, 149, 89, 56, 55, 51, 50, 6, 5, 0),
        )
    }

    @Test
    fun `it only gets more if there is no way around it`() {
        assertEquals(listOf<Int?>(20, 20, 20, 35), timesLeft(20, 24, 30, 31))
        assertEquals(listOf<Int?>(120, 120, 180), timesLeft(130, 155, 156))
        assertEquals(listOf<Int?>(5, 5, 15), timesLeft(4, 11, 12))
    }

    @Test
    fun `a download that hardly moves takes long, and nothing else`() {
        val week = 7 * 24 * 60 * 60

        assertEquals(listOf<Int?>(week, week, 3_600), timesLeft(Int.MAX_VALUE, week + 9, 3_600))
    }

    @Test
    fun `what was not there yet does not wait`() {
        numbers.steady(Progress(bytesPerSecond = 1_000))

        assertEquals(
            Progress(bytesPerSecond = 1_000, secondsLeft = 30),
            numbers.steady(Progress(bytesPerSecond = 5_000, secondsLeft = 30)),
        )
    }

    @Test
    fun `a single line without a number does not hide it`() {
        assertEquals(
            listOf<Long?>(M(2), M(2), M(2), null),
            speeds(M(2), null, M(2), null, pause = 2),
        )
    }

    @Test
    fun `the numbers begin anew if nothing arrives for a while`() {
        val running = Progress(fraction = 0.4f, bytesPerSecond = M(4), secondsLeft = 20)

        val stalled = numbers.stalled(numbers.steady(running))
        assertEquals(Progress(fraction = 0.4f, bytesPerSecond = 0), stalled)
        time += 3.seconds
        assertEquals(running, numbers.steady(running))
    }

    @Test
    fun `nothing but words while the parts are put together`() {
        val processing = Progress(Progress.Stage.Processing)
        speeds(M(2))

        assertEquals(processing, numbers.steady(processing))
        assertEquals(listOf<Long?>(M(9)), speeds(M(9), pause = 0))
    }

    @Test
    fun `the share is never held back`() {
        val shares = List(5) { numbers.steady(Progress(fraction = it / 10f)).fraction }

        assertEquals(listOf<Float?>(0f, 0.1f, 0.2f, 0.3f, 0.4f), shares)
    }

    @Test
    fun `a speed has two digits`() {
        val speeds = listOf<Long>(0, 7, 99, 842, 995, 1_240_000, 12_499_999, 115_000_000)

        assertEquals(
            listOf<Long>(0, 7, 99, 840, 1_000, M(12) / 10, M(12), M(120)),
            speeds.map(Long::roundedSpeed),
        )
    }

    @Test
    fun `hours are left in steps of five minutes`() {
        assertEquals(listOf(3_600, 3_600, 4_800, 86_400), timeSteps(3_590, 3_700, 4_900, 86_300))
        assertEquals(listOf(5, 5, 10, 55, 60, 60, 120), timeSteps(0, 5, 6, 55, 56, 89, 90))
    }

    private fun timeSteps(vararg seconds: Int) = seconds.map(::roundedTimeLeft)

    /** So many megabytes. */
    @Suppress("TestFunctionName") private fun M(bytes: Int): Long = bytes * 1_000_000L
}
