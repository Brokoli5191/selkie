package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.download.Progress.Stage
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTrackerTest {
    private val merged =
        MediaInfo(
            streams =
                listOf(
                    MediaStream("v", "mp4", videoCodec = "avc1", size = 900),
                    MediaStream("a", "m4a", audioCodec = "mp4a", size = 100),
                ),
        )
    private val single = MediaInfo(streams = listOf(MediaStream("c", "mp4", "avc1", "mp4a")))
    private val time = TestTimeSource()

    private fun transfer(format: String, percent: Int) =
        "selkie-transfer|$format|downloading|$percent|100|NA|NA|NA"

    private fun finished(format: String) = "selkie-transfer|$format|finished|100|100|NA|NA|NA"

    private fun processing(step: String) = "selkie-processing|$step|started|mp4"

    private fun played(seconds: Int) =
        "size=      18kB time=00:00:%02d.00 bitrate=  74.5kbits/s speed= 709x".format(seconds)

    private fun ProgressTracker.updateAll(vararg lines: String) = lines.mapNotNull(::update)

    private fun assertNeverGoesBack(progress: List<Progress>) {
        val fractions = progress.mapNotNull(Progress::fraction)
        assertEquals(fractions.sorted(), fractions)
    }

    @Test
    fun `video and sound together run from start to end only once`() {
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(merged)) }

        val progress =
            tracker.updateAll(
                transfer("v", 50),
                finished("v"),
                transfer("a", 0),
                transfer("a", 50),
                finished("a"),
            )

        // Nothing new comes from the line that says that the sound is at its beginning.
        val expected = listOf(0.45f, 0.9f, 0.95f, 1f)
        assertEquals(expected.size, progress.size)
        expected.zip(progress).forEach { (e, p) -> assertEquals(e, p.fraction!!, 0.001f) }
    }

    @Test
    fun `the bitrate decides if a size is missing`() {
        val streams =
            listOf(
                MediaStream("v", bitrate = 300.0, size = 900),
                MediaStream("a", bitrate = 100.0),
            )
        val tracker =
            ProgressTracker().apply { begin(AnnouncedMedia(MediaInfo(streams = streams))) }

        assertEquals(0.75f, tracker.update(finished("v"))?.fraction)
    }

    @Test
    fun `without sizes and bitrates it still goes on`() {
        val streams = listOf(MediaStream("v"), MediaStream("a"))
        val tracker =
            ProgressTracker().apply { begin(AnnouncedMedia(MediaInfo(streams = streams))) }

        assertNeverGoesBack(
            tracker.updateAll(transfer("v", 90), finished("v"), transfer("a", 1), finished("a")),
        )
    }

    @Test
    fun `the time that is left includes the sound`() {
        val tracker = ProgressTracker(time = time).apply { begin(AnnouncedMedia(merged)) }

        // Half of the video has taken ten seconds, and all of the sound is a tenth of everything.
        assertEquals(12, tracker.goOn(transfer("v", 0), transfer("v", 50))?.secondsLeft)
        assertEquals(2, tracker.update(finished("v"))?.secondsLeft)
    }

    /** What the last of the [lines] says if there are ten seconds between them. */
    private fun ProgressTracker.goOn(vararg lines: String): Progress? =
        lines.map { line -> update(line).also { time += 10.seconds } }.last()

    @Test
    fun `the time that is left includes the other parts of a post`() {
        val tracker = ProgressTracker(time = time)
        tracker.begin(AnnouncedMedia(single, position = 2, count = 4))

        val progress = tracker.goOn(transfer("c", 0), transfer("c", 50))

        assertEquals(10 + 2 * 20, progress?.secondsLeft)
    }

    @Test
    fun `aria2c only knows about the file that it downloads`() {
        val tracker = ProgressTracker()
        tracker.begin(AnnouncedMedia(single, position = 1, count = 4))

        val progress = tracker.update("[#2089b0 40MiB/80MiB(50%) CN:1 DL:2.0MiB ETA:20s]")

        assertEquals(20 + 3 * 40, progress?.secondsLeft)
    }

    @Test
    fun `a moment without a signal hardly changes the time that is left`() {
        val tracker = ProgressTracker(time = time).apply { begin(AnnouncedMedia(single)) }
        fun line(kilobytes: Int) = "selkie-transfer|c|downloading|${kilobytes}000|100000|NA|NA|NA"
        for (kilobytes in 0..40) {
            tracker.update(line(kilobytes))
            time += 1.seconds
        }

        time += 4.seconds
        val progress = tracker.update(line(41))

        assertEquals(200L, progress?.bytesPerSecond)
        assertEquals("It would be 295 seconds with that speed", 74, progress?.secondsLeft)
    }

    @Test
    fun `what was there already has not just arrived`() {
        val tracker = ProgressTracker(time = time).apply { begin(AnnouncedMedia(single)) }

        val progress = tracker.goOn(transfer("c", 40), transfer("c", 50))

        assertEquals(1L, progress?.bytesPerSecond)
        assertEquals(50, progress?.secondsLeft)
    }

    @Test
    fun `nobody knows how long it takes without a size`() {
        val tracker = ProgressTracker(time = time).apply { begin(AnnouncedMedia(single)) }
        fun line(bytes: Int) = "selkie-transfer|c|downloading|$bytes|NA|NA|NA|NA"

        val progress = tracker.goOn(line(0), line(5_000))

        assertEquals(Progress(bytesPerSecond = 500), progress)
    }

    @Test
    fun `subtitles do not count`() {
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(merged)) }

        assertNull(tracker.update(finished("NA")))
    }

    @Test
    fun `aria2c does not start over with the sound either`() {
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(merged)) }

        val progress =
            tracker.updateAll(
                "[#df5ffd 1MiB/57MiB(1%) CN:10 DL:513KiB ETA:1m53s]",
                "[#df5ffd 56MiB/57MiB(98%) CN:10 DL:513KiB]",
                finished("v"),
                "[#2089b0 1MiB/2MiB(50%) CN:1 DL:513KiB ETA:3s]",
                finished("a"),
            )

        assertNeverGoesBack(progress)
        assertEquals(1f, progress.last().fraction)
        // 113 for the video, and the sound takes as long as its size tells.
        assertEquals(126, progress.first().secondsLeft)
    }

    @Test
    fun `a post with two videos has one progress`() {
        val tracker = ProgressTracker()

        tracker.begin(AnnouncedMedia(single, position = 1, count = 2))
        val first = tracker.updateAll(transfer("c", 50), finished("c"), processing("MoveFiles"))
        tracker.begin(AnnouncedMedia(single, position = 2, count = 2))
        val second = tracker.updateAll(transfer("c", 50), finished("c"))

        assertNeverGoesBack(first + second)
        assertEquals(0.5f, first.last().fraction)
        assertEquals(1f, second.last().fraction)
    }

    // A command does not say how many videos it still has before it.
    @Test
    fun `nobody claims that the last video of a command is there`() {
        val converting =
            ProgressTracker().updateAll(finished("c"), processing("ExtractAudio")).last()

        assertEquals(Progress(Stage.Processing, fraction = 1f), converting)
        assertTrue(converting.isFinishing)
    }

    @Test
    fun `merging begins after both streams are there`() {
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(merged)) }

        val tooEarly = tracker.updateAll(processing("ThumbnailsConvertor"), finished("v"))
        tracker.update(finished("a"))
        val merging = tracker.update(processing("Merger"))

        assertTrue(tooEarly.none { it.stage == Stage.Processing })
        assertEquals(Progress(Stage.Processing), merging)
    }

    @Test
    fun `a clip moves with what ffmpeg has written`() {
        val tracker = ProgressTracker(clips = listOf(10)).apply { begin(AnnouncedMedia(single)) }

        assertEquals(0.5f, tracker.update(played(5))?.fraction)
        // The last key frame can be behind the end of the clip.
        assertEquals(1f, tracker.update(played(12))?.fraction)
    }

    @Test
    fun `a live stream only says how much there is of it`() {
        val live = single.copy(isLive = true)
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(live)) }

        assertEquals(Progress(secondsRecorded = 5), tracker.update(played(5)))
        // ffmpeg says so twice a second.
        assertNull(tracker.update(played(5)))
        assertEquals(Progress(secondsRecorded = 6), tracker.update(played(6)))

        // Whatever ffmpeg does with the file afterwards is no recording.
        tracker.updateAll(finished("c"), processing("FixupM3u8"))
        assertNull(tracker.update(played(2)))
    }

    @Test
    fun `nobody wants to know how much ffmpeg has written of any other video`() {
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(single)) }

        assertNull(tracker.update(played(5)))
    }

    @Test
    fun `a clip in fragments moves with them`() {
        val tracker = ProgressTracker(clips = listOf(10)).apply { begin(AnnouncedMedia(merged)) }

        val progress =
            tracker.updateAll(
                transfer("v", 50),
                finished("v"),
                transfer("a", 50),
                finished("a"),
                // Now ffmpeg cuts them.
                played(0),
                played(10),
                finished("v+a"),
            )

        val expected = listOf(0.45f, 0.9f, 0.95f, 1f)
        assertEquals(expected.size, progress.size)
        expected.zip(progress).forEach { (e, p) -> assertEquals(e, p.fraction!!, 0.001f) }
        assertEquals(Stage.Processing, tracker.update(processing("MoveFiles"))?.stage)
    }

    @Test
    fun `a clip does not go back if only its picture is in fragments`() {
        val tracker = ProgressTracker(clips = listOf(10)).apply { begin(AnnouncedMedia(merged)) }

        val progress = tracker.updateAll(finished("v"), played(1), played(10), finished("v+a"))

        assertNeverGoesBack(progress)
        assertEquals(1f, progress.last().fraction)
    }

    @Test
    fun `the cover of a song does not stop the progress of a clip`() {
        val tracker = ProgressTracker(clips = listOf(10)).apply { begin(AnnouncedMedia(single)) }

        // The order of a real run: the cover is converted before the download begins.
        tracker.update(processing("ThumbnailsConvertor"))
        val progress = tracker.update(played(5))

        assertEquals(Progress(Stage.Downloading, 0.5f), progress)
    }

    @Test
    fun `several clips have one progress`() {
        val tracker = ProgressTracker(clips = listOf(10, 10))

        // yt-dlp announces every clip like a video of its own.
        tracker.begin(AnnouncedMedia(single))
        val first = tracker.updateAll(played(5), played(10), finished("c"), processing("MoveFiles"))
        tracker.begin(AnnouncedMedia(single))
        val second = tracker.updateAll(played(5), played(10), finished("c"))

        assertNeverGoesBack(first + second)
    }

    @Test
    fun `the same state is not reported twice`() {
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(merged)) }

        tracker.update(transfer("v", 50))

        assertNull(tracker.update(transfer("v", 50)))
    }

    @Test
    fun `works without knowing the streams`() {
        val tracker = ProgressTracker()

        assertEquals(0.5f, tracker.update(transfer("c", 50))?.fraction)
        assertNull(tracker.update(processing("SponsorBlock")))
        tracker.update(finished("c"))
        assertEquals(Stage.Processing, tracker.update(processing("MoveFiles"))?.stage)
    }

    @Test
    fun `aria2c can say twice that a file is complete`() {
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(merged)) }

        val progress =
            tracker.updateAll(
                "[#df5ffd 57MiB/57MiB(100%) CN:1 DL:513KiB]",
                "[#df5ffd 57MiB/57MiB(100%) CN:1 DL:0B]",
            )

        // The second line must not count for the sound, which has not even begun.
        assertEquals(progress.first().fraction, progress.last().fraction)
        assertTrue(progress.last().fraction!! < 1f)
    }

    @Test
    fun `the pieces that aria2c downloads are not taken for the whole stream`() {
        val tracker = ProgressTracker().apply { begin(AnnouncedMedia(merged)) }

        val progress =
            tracker.updateAll(
                "[dashsegments] Total fragments: 8",
                "[#df5ffd 1MiB/1MiB(100%) CN:1 DL:513KiB]",
                "[#2089b0 1MiB/1MiB(100%) CN:1 DL:513KiB]",
                finished("v"),
                finished("a"),
            )

        assertNeverGoesBack(progress)
        assertTrue(progress.dropLast(2).all { it.fraction == null })
        assertEquals(1f, progress.last().fraction)
    }
}
