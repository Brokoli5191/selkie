package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** The lines are from real runs of yt-dlp 2026.12.12 and of the ffmpeg 7.1.1 in the app. */
class GapWatcherTest {
    /** Why the program is stopped, or null if all is well at its end. */
    private fun follow(lines: List<String>, allowsGaps: Boolean = true): ErrorCategory? {
        val gaps = GapWatcher(allowsGaps)
        return try {
            lines.forEach(gaps::follow)
            gaps.finish()
            null
        } catch (e: GapException) {
            assertEquals("The last line is the reason", lines.last(), e.message)
            e.category
        }
    }

    private fun total(fragments: Int) = "[hlsnative] Total fragments: $fragments"

    /** yt-dlp goes on without the fragment. */
    private fun withoutFragment(number: Int, error: String) =
        listOf(
            "[download] Got error: $error. Retrying fragment $number (10/10)...",
            "[download] fragment not found; Skipping fragment $number ...",
        )

    private fun opening(number: Int) =
        "[hls @ 0x561601f7b740] Opening 'https://odd.test/clip$number.ts' for reading"

    /** ffmpeg goes on without the fragment. */
    private fun withoutSegment(number: Int, vararg reason: String) =
        listOf(opening(number)) +
            reason +
            listOf(
                "[hls @ 0x561601f7b740] Failed to open segment $number of playlist 0",
                "[hls @ 0x561601f7b740] Segment $number of playlist 0 failed too many times, " +
                    "skipping",
            )

    // yt-dlp

    @Test
    fun `several connections can fail at the same time`() {
        val (first, withoutFirst) = withoutFragment(5, NOT_FOUND)
        val (second, withoutSecond) = withoutFragment(6, NOT_FOUND)
        val (broken, withoutBroken) = withoutFragment(6, "The read operation timed out")

        assertNull(follow(listOf(total(800), first, second, withoutFirst, withoutSecond)))
        assertEquals(
            ErrorCategory.Network,
            follow(listOf(total(800), broken, first, withoutFirst, withoutBroken)),
        )
    }

    @Test
    fun `a gap because of the connection is one too many`() {
        val broken =
            "('Connection aborted.', RemoteDisconnected('Remote end closed connection without " +
                "response'))"

        for (error in listOf(broken, "HTTP Error 503: Service Unavailable")) {
            val lines = listOf(total(800)) + withoutFragment(5, error)
            assertEquals(error, ErrorCategory.Network, follow(lines))
        }
    }

    @Test
    fun `a website may lack one fragment and some more of a long video`() {
        fun lacking(count: Int, of: Int) =
            listOf(total(of)) + (1..count).flatMap { withoutFragment(it, NOT_FOUND) }

        assertNull(follow(lacking(1, of = 8)))
        assertEquals(ErrorCategory.Unknown, follow(lacking(2, of = 8)))
        assertNull(follow(lacking(5, of = 200)))
        assertEquals(ErrorCategory.Unknown, follow(lacking(6, of = 200)))
    }

    @Test
    fun `picture and sound may lack a fragment each`() {
        val each = listOf(total(8)) + withoutFragment(8, NOT_FOUND)

        assertNull(follow(each + each))
    }

    @Test
    fun `a missing fragment does not excuse a broken connection`() {
        val lines =
            listOf(total(800)) +
                withoutFragment(5, NOT_FOUND) +
                "[download] fragment not found; Skipping fragment 6 ..."

        assertEquals(ErrorCategory.Network, follow(lines))
    }

    @Test
    fun `not every refusal means that there is nothing`() {
        val gone = listOf(400, 403, 404, 410, 451)
        val later = listOf(401, 407, 408, 425, 429, 500, 502)

        for (code in gone + later) {
            val lines = listOf(total(8)) + withoutFragment(5, "HTTP Error $code: Whatever")
            assertEquals("$code", ErrorCategory.Network.takeIf { code in later }, follow(lines))
        }
    }

    // The first attempt, in which nothing may be missing

    private fun refused(number: Int, times: Int, error: String = NOT_FOUND) =
        "[download] Got error: $error. Retrying fragment $number ($times/10)..."

    @Test
    fun `yt-dlp does not ask for ever for what a website does not have`() {
        val lines = listOf(total(8)) + (1..3).map { refused(8, it) }

        assertEquals(ErrorCategory.Unknown, follow(lines, allowsGaps = false))
        assertNull(follow(lines.dropLast(1), allowsGaps = false))
        assertNull("It is allowed then", follow(lines))
    }

    @Test
    fun `yt-dlp has all its time if it is something else`() {
        val busy = "HTTP Error 503: Service Unavailable"
        val others = (1..3).map { refused(it, 1) }
        val inBetween = listOf(refused(8, 1), refused(8, 2), refused(8, 3, busy), refused(8, 4))
        val lines =
            listOf(total(8)) + others + inBetween + (1..9).map { refused(5, it, "Timed out") }

        assertNull(follow(lines, allowsGaps = false))
    }

    // For example if it has got another answer in between.
    @Test
    fun `the end of its attempts counts as well`() {
        fun gaveUp(error: String) =
            listOf("[download] Got error: $error. Giving up after 10 retries")

        assertEquals(ErrorCategory.Unknown, follow(gaveUp(NOT_FOUND), allowsGaps = false))
        assertNull(follow(gaveUp("HTTP Error 429: Too Many Requests"), allowsGaps = false))
        assertNull(follow(gaveUp("The read operation timed out"), allowsGaps = false))
    }

    // ffmpeg

    @Test
    fun `ffmpeg does not go on without a part of a clip`() {
        val lines = listOf(opening(6)) + withoutSegment(7)

        assertEquals(ErrorCategory.Network, follow(lines))
        assertEquals(ErrorCategory.Network, follow(listOf(DASH)))
    }

    @Test
    fun `ffmpeg may leave out one piece that a website does not have`() {
        val gone = "[http @ 0x557fdcfd0540] HTTP error 404 Not Found"

        for (without in listOf(withoutSegment(7, gone), listOf(gone, DASH))) {
            assertNull(follow(without + opening(9)))
            assertEquals(ErrorCategory.Unknown, follow(without + without))
            // The links may be too old, and new ones cost nothing.
            assertEquals(ErrorCategory.Unknown, follow(without, allowsGaps = false))
        }
    }

    @Test
    fun `picture and sound of a clip may lack the same piece`() {
        val picture = withoutSegment(7, "[http @ 0x557fdcfd0540] HTTP error 404 Not Found")
        val sameList = picture.map { it.replace("playlist 0", "playlist 1") }
        val otherList = picture.map { it.replace("0x561601f7b740", "0x561601f91c40") }

        assertNull(follow(picture + sameList + otherList))
        assertEquals(ErrorCategory.Unknown, follow(picture + otherList + picture))
    }

    // It takes the end of the connection for the end of the piece.
    @Test
    fun `ffmpeg does not notice when a connection breaks inside a piece`() {
        val broken = "[tls @ 0x7f7837e27a00] IO error: Connection reset by peer"
        val next =
            listOf(
                "[tls @ 0x7f7837e27a00] The specified session has been invalidated for some reason.",
                "[hls @ 0x561601f7b740] keepalive request failed for 'https://odd.test/clip7.ts' " +
                    "with error: 'I/O error' when opening url, retrying with new connection",
            )
        val lines = listOf(opening(5), "[tls @ 0x7f7837e27a00] Error in the pull function.", broken)

        for (all in listOf(lines, lines + opening(6), lines + next)) {
            val gaps = GapWatcher(allowsGaps = false)
            val error =
                assertThrows(GapException::class.java) {
                    all.forEach(gaps::follow)
                    gaps.finish()
                }
            assertEquals(ErrorCategory.Network, error.category)
            assertEquals(broken, error.message)
        }
        val silent = "[tls @ 0x7f4696e2a340] IO error: Connection timed out"
        assertEquals(ErrorCategory.Network, follow(listOf(silent)))
    }

    @Test
    fun `a connection may break between two pieces`() {
        val closed =
            listOf(
                "[tls @ 0x7f590c01e2c0] Error in the pull function.",
                "[tls @ 0x7f590c01e2c0] IO error: End of file",
            )
        val reset =
            listOf(
                "[tls @ 0x7f590c01ed40] Error in the pull function.",
                "[tls @ 0x7f590c01ed40] IO error: Connection reset by peer",
                "[hls @ 0x561601f7b740] keepalive request failed for 'https://odd.test/clip7.ts' " +
                    "with error: 'Connection reset by peer' when opening url, retrying with new " +
                    "connection",
            )

        assertNull(follow(closed + opening(6) + reset + opening(7) + reset + opening(8)))
    }

    // It asks for the next piece while it still reads the one before, and again and again until it
    // gets it. At the end of a clip, nobody needs that piece.
    @Test
    fun `asking for a piece in advance may fail`() {
        val timedOut =
            listOf(
                "[tls @ 0x7f70bde25580] Error in the pull function.",
                "[tls @ 0x7f70bde25580] IO error: Connection timed out",
            )
        val replaced =
            "[hls @ 0x561601f7b740] keepalive request failed for 'https://odd.test/clip7.ts' " +
                "with error: 'Connection timed out' when opening url, retrying with new connection"
        val notOpened = "[hls @ 0x561601f7b740] Failed to open segment 7 of playlist 0"
        val failed = timedOut + replaced + opening(7) + timedOut + notOpened + opening(7)

        assertNull(follow(failed + timedOut + notOpened, allowsGaps = false))
        assertNull(follow(failed + opening(8), allowsGaps = false))
        assertEquals(
            "It did need this one",
            ErrorCategory.Network,
            follow(failed + withoutSegment(7, *timedOut.toTypedArray()), allowsGaps = false),
        )
        // The line in between says that this was about another connection.
        val other = "[https @ 0x557fdcfd0540] HTTP error 503 Service Unavailable"
        val broken = timedOut + opening(8) + other + notOpened
        assertThrows(GapException::class.java) {
            GapWatcher(allowsGaps = false).run {
                broken.forEach(::follow)
                finish()
            }
        }
    }

    @Test
    fun `ffmpeg does not take the first half of a file for all of it`() {
        val lines =
            listOf(
                "[http @ 0x557fdcfd0540] Stream ends prematurely at 1503405, should be 3432648",
                "[https @ 0x557fdcfd0540] Stream ends prematurely at 1503405, should be 3432648",
                "[in#0/mov,mp4,m4a,3gp,3g2,mj2 @ 0x557fdd01e640] Error during demuxing: I/O error",
                "[in#1/mov,mp4,m4a,3gp,3g2,mj2 @ 0x557fdd01e640] Error during demuxing: " +
                    "Input/output error",
                "[in#0/hls @ 0x557fdd01e640] Error during demuxing: Connection reset by peer",
                "[in#0/hls @ 0x557fdd01e640] Error during demuxing: Software caused connection " +
                    "abort",
            )

        for (line in lines) assertEquals(line, ErrorCategory.Network, follow(listOf(line)))
    }

    @Test
    fun `nothing is missing as long as a new attempt succeeds`() {
        val lines =
            listOf(
                "[info] x: Downloading 1 format(s): 0",
                total(8),
                "[download] Destination: /tasks/1/parts/Skipping fragment 5 .mp4",
                "[download] Got error: HTTP Error 404: Not Found. Retrying fragment 5 (1/10)...",
                "[hls @ 0x561601f7b740] Skip ('#EXT-X-VERSION:3')",
                opening(7),
                "[hls @ 0x561601f7b740] Failed to open segment 7 of playlist 0",
                "[mpegts @ 0x561601f8a100] Packet corrupt (stream = 0, dts = 1206000).",
                "[in#0/hls @ 0x561601f7b740] Error during demuxing: Invalid data found when " +
                    "processing input",
                "ERROR: unable to download video data: HTTP Error 404: Not Found",
            )

        assertNull(follow(lines))
        assertNull(follow(lines, allowsGaps = false))
    }

    // Live streams

    private fun followLive(vararg lines: String): ErrorCategory? {
        val gaps = GapWatcher(allowsGaps = false)
        return try {
            lines.forEach(gaps::followLive)
            null
        } catch (e: GapException) {
            assertFalse("What is there is still good", e.isSkipped)
            e.category
        }
    }

    @Test
    fun `a live stream may have gaps`() {
        val lines =
            withoutSegment(7) +
                withoutSegment(8) +
                "[tls @ 0x7f7837e27a00] IO error: Connection reset by peer" +
                "[hls @ 0x561601f7b740] Skip ('#EXT-X-VERSION:3')" +
                "[dash @ 0x7fdbfa815180] No longer receiving stream_index 1"

        assertNull(followLive(*lines.toTypedArray()))
    }

    @Test
    fun `programs do not say that a live stream has broken off`() {
        val lines =
            listOf(
                "[hls @ 0x7fe11a9f3540] Failed to reload playlist 0",
                "[in#0/flv @ 0x557fdd01e640] Error during demuxing: Connection timed out",
                "[download] Got error: ('Connection broken: IncompleteRead(4096 bytes read)', " +
                    "IncompleteRead(4096 bytes read)). Retrying (1/10)...",
            )

        for (line in lines) assertEquals(line, ErrorCategory.Network, followLive(line))
    }

    // It does not wait for what is not there yet, so it never comes back to the stream.
    @Test
    fun `ffmpeg may not run ahead of a live stream`() {
        val sound = DASH.replace("0x55c791399740", "0x55c7913a1180")
        val few = List(10) { listOf(DASH, sound) }.flatten().toTypedArray()

        assertNull(followLive(*few))
        assertEquals(ErrorCategory.Network, followLive(*few, sound))
    }

    private companion object {
        const val NOT_FOUND = "HTTP Error 404: Not Found"
        const val DASH = "[dash @ 0x55c791399740] Failed to open fragment of playlist"
    }
}
