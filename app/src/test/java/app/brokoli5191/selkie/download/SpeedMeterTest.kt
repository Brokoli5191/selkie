package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.download.ProgressLine.Transfer
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedMeterTest {
    private val time = TestTimeSource()
    private val meter = SpeedMeter(time, average = 5.seconds)

    @Test
    fun `does not begin anew with each part of a file`() {
        val speeds =
            recordedParts().mapNotNull { (pause, line) ->
                time += pause
                val transfer = ProgressParser.parse(line) as Transfer
                meter.measure(transfer.formatId, transfer.bytes!!)
            }

        // 150 MB in 12 seconds. What yt-dlp said was between 1 kB/s and 17 MB/s all the time.
        assertTrue(
            "${speeds.min()} to ${speeds.max()}",
            speeds.all { it in 10_000_000..17_000_000 },
        )
    }

    @Test
    fun `only the last seconds count`() {
        meter.measure("v", 0)
        repeat(10) {
            time += 1.seconds
            meter.measure("v", (it + 1) * 1_000L)
        }
        val slower =
            List(6) {
                time += 1.seconds
                meter.measure("v", 10_000L + (it + 1) * 100)
            }

        assertEquals(listOf<Long?>(820, 640, 460, 280, 100, 100), slower)
    }

    @Test
    fun `needs a second to know something`() {
        assertNull(meter.measure("v", 0))
        time += 900.milliseconds
        assertNull(meter.measure("v", 900))
        time += 100.milliseconds
        assertEquals(1_000L, meter.measure("v", 1_000))
    }

    @Test
    fun `what was there before does not count`() {
        meter.measure("v", 5_000_000)
        time += 2.seconds

        assertEquals(1_000L, meter.measure("v", 5_002_000))
    }

    @Test
    fun `the sound goes on where the video has ended`() {
        meter.measure("v", 0)
        time += 2.seconds
        meter.measure("v", 2_000)
        meter.measure("a", 0)
        time += 1.seconds

        assertEquals(1_000L, meter.measure("a", 1_000))
    }

    @Test
    fun `nothing gets lost if a part begins anew`() {
        meter.measure("v", 0)
        time += 1.seconds
        meter.measure("v", 1_000)
        meter.measure("v", 400)
        time += 1.seconds

        assertEquals(1_000L, meter.measure("v", 1_400))
    }

    @Test
    fun `a break counts as well`() {
        meter.measure("v", 0)
        time += 1.seconds
        meter.measure("v", 1_000)
        time += 9.seconds

        assertEquals(100L, meter.measure("v", 1_900))
    }
}

/**
 * What yt-dlp has said about a download at 100 Mbit/s that came in parts of 10 MB, with the time
 * before each line.
 */
internal fun recordedParts(): List<Pair<kotlin.time.Duration, String>> {
    var last = 0
    return File("src/test/resources/progress/parts.txt").readLines().map { row ->
        val (millis, line) = row.split(' ', limit = 2)
        (millis.toInt() - last).milliseconds to line.also { last = millis.toInt() }
    }
}
