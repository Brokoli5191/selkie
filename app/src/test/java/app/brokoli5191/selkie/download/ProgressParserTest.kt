package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.download.ProgressLine.Transfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** All lines are from real runs of yt-dlp 2026.12.12, aria2c 1.37 and ffmpeg. */
class ProgressParserTest {
    private fun transfer(line: String) = ProgressParser.parse(line) as Transfer

    @Test
    fun `reads a line of our own template`() {
        val line = "selkie-transfer|v|downloading|28210|112840|NA|NA|NA"

        assertEquals(Transfer("v", 0.25f, bytes = 28210), ProgressParser.parse(line))
    }

    @Test
    fun `uses the estimate if the size is not known`() {
        val line = "selkie-transfer|hls-720|downloading|50|NA|200.5|1|8"

        assertEquals(50 / 200.5f, transfer(line).fraction!!, 0.001f)
    }

    @Test
    fun `counts the fragments if there is no size at all`() {
        val line = "selkie-transfer|hls-720|downloading|50|NA|NA|2|8"

        assertEquals(Transfer("hls-720", 0.25f, bytes = 50), ProgressParser.parse(line))
    }

    @Test
    fun `an estimate that was too low does not lead beyond the end`() {
        val line = "selkie-transfer|hls-720|downloading|300|NA|200|7|8"

        assertEquals(1f, transfer(line).fraction)
    }

    @Test
    fun `knows how much there is of a live stream but not how far it is`() {
        val line = "selkie-transfer|mp4|downloading|130048|NA|NA|NA|NA"

        assertEquals(Transfer("mp4", null, bytes = 130048), ProgressParser.parse(line))
    }

    @Test
    fun `an empty file that is finished is complete`() {
        val line = "selkie-transfer|NA|finished|0|0|NA|NA|NA"

        assertEquals(
            Transfer("NA", 1f, isFinished = true, bytes = 0),
            ProgressParser.parse(line),
        )
    }

    @Test
    fun `knows whether a step has begun or is done`() {
        assertEquals(
            ProgressLine.Processing("EmbedThumbnail", isFinished = false, fileType = "mp4"),
            ProgressParser.parse("selkie-processing|EmbedThumbnail|started|mp4"),
        )
        assertEquals(
            ProgressLine.Processing("EmbedThumbnail", isFinished = true, fileType = "mp4"),
            ProgressParser.parse("selkie-processing|EmbedThumbnail|finished|mp4"),
        )
    }

    @Test
    fun `reads what yt-dlp prints without a template`() {
        assertEquals(
            Transfer(null, 0.136f, secondsLeft = 0),
            ProgressParser.parse("[download]  13.6% of  110.20KiB at   12.83MiB/s ETA 00:00"),
        )
        assertEquals(
            Transfer(null, 0.009f),
            ProgressParser.parse("[download]   0.9% of  110.20KiB at  Unknown B/s ETA Unknown"),
        )
        assertEquals(
            Transfer(null, 1f),
            ProgressParser.parse("[download] 100% of  110.20KiB in 00:00:00 at 8.58MiB/s"),
        )
    }

    @Test
    fun `reads estimated sizes and hours`() {
        val line = "[download]   5.0% of ~  12.20GiB at  500.00KiB/s ETA 01:02:03 (frag 5/100)"

        assertEquals(Transfer(null, 0.05f, secondsLeft = 3723), ProgressParser.parse(line))
    }

    @Test
    fun `a download of unknown size is progress as well`() {
        // Otherwise the log of a command gets several of these every second.
        val line = "[download]  255.00KiB at  509.24KiB/s (00:00:00)"

        assertNotNull(ProgressParser.parse(line))
    }

    @Test
    fun `other lines about a download are no progress`() {
        assertNull(ProgressParser.parse("[download] Destination: 100% of nothing [x].mp4"))
        assertNull(ProgressParser.parse("[download] Downloading item 1 of 2"))
        assertNull(ProgressParser.parse("[download] a.mp4 has already been downloaded"))
    }

    @Test
    fun `reads the lines of aria2c`() {
        assertEquals(
            Transfer(null, 0f, 513 * 1024, 113, aria2cId = "df5ffd"),
            ProgressParser.parse("[#df5ffd 512KiB/57MiB(0%) CN:10 DL:513KiB ETA:1m53s]"),
        )
        assertEquals(
            Transfer(null, 0.5f, 2 * 1024 * 1024, 3723, aria2cId = "2089b0"),
            ProgressParser.parse("[#2089b0 16.6GiB/33.2GiB(50%) CN:1 DL:2.0MiB ETA:1h2m3s]"),
        )
        assertEquals(
            Transfer(null, 0.5f, 0, aria2cId = "2089b0"),
            ProgressParser.parse("[#2089b0 16.6MiB/33.2MiB(50%) CN:1 DL:0B]"),
        )
    }

    @Test
    fun `reads how far ffmpeg is`() {
        assertEquals(
            ProgressLine.Played(65.5f),
            ProgressParser.parse(
                "frame=  123 fps= 25 q=-1.0 size=    1024kB time=00:01:05.50 bitrate= 74.5kbits/s",
            ),
        )
        assertEquals(
            ProgressLine.Played(1.99f),
            ProgressParser.parse(
                "size=      18kB time=00:00:01.99 bitrate=  74.5kbits/s speed= 709x",
            ),
        )
        assertNull(ProgressParser.parse("size=       0kB time=N/A bitrate=N/A speed=N/A    "))
    }

    @Test
    fun `reads the speed if aria2c downloads several files`() {
        assertEquals(
            Transfer(null, null, (3.2 * 1024 * 1024).toLong()),
            ProgressParser.parse("[DL:3.2MiB][#2089b0 1.1MiB/2.0MiB(55%)][#6f2d11 0B/0B]"),
        )
    }
}
