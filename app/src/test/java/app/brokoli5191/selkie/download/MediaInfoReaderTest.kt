package app.brokoli5191.selkie.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The lines were written by yt-dlp 2026.12.12. */
class MediaInfoReaderTest {
    @get:Rule val folder = TemporaryFolder()

    private val merged =
        """{"info":{"id": "abc123", "title": "Gr\u00fc\u00dfe: \"Test\" / Clip", """ +
            """"extractor_key": "Youtube", "webpage_url": "https://example.com/watch?v=abc123", """ +
            """"uploader": "Uploader", "duration": 6, "thumbnail": "http://127.0.0.1/thumb.png", """ +
            """"format_id": "v+a", "ext": "mp4", "vcodec": "mp4v", "acodec": "aac", "tbr": 0},""" +
            """"post":{},"formats":[{"format_id": "v", "ext": "mp4", "vcodec": "mp4v", """ +
            """"acodec": "none"}, {"format_id": "a", "ext": "m4a", "vcodec": "none", """ +
            """"acodec": "aac"}]}"""

    private fun part(number: Int) =
        """{"info":{"id": "two-$number", "title": "Post with two videos ($number)", """ +
            """"extractor_key": "HTML5MediaEmbed", "webpage_url": "http://127.0.0.1/two.html", """ +
            """"format_id": "0", "ext": "mp4"},"post":{"playlist_id": "two", """ +
            """"playlist_title": "Post with two videos", """ +
            """"playlist_autonumber": $number, "n_entries": 2},"formats":[]}"""

    private fun info(fields: String) =
        MediaInfoReader.parse("""{"info":{"id": "1", $fields},"post":{},"formats":[]}""").info

    @Test
    fun `reads a video with separate sound`() {
        val media = MediaInfoReader.parse(merged)

        assertEquals("Grüße: \"Test\" / Clip", media.info.title)
        assertEquals("Uploader", media.info.uploader)
        assertEquals(6, media.info.duration)
        assertEquals(
            listOf(
                MediaStream("v", "mp4", videoCodec = "mp4v"),
                MediaStream("a", "m4a", audioCodec = "aac"),
            ),
            media.info.streams,
        )
        assertEquals(media.info, media.whole)
    }

    @Test
    fun `the parts of a post belong together`() {
        val media = MediaInfoReader.parse(part(2))

        assertEquals(2, media.position)
        assertEquals(2, media.count)
        assertEquals("Post with two videos (2)", media.info.title)
        assertEquals("Post with two videos", media.whole.title)
        assertEquals("http://127.0.0.1/two.html", media.whole.webpageUrl)
        assertEquals("two", media.whole.id)
        assertEquals("Every part says the same", MediaInfoReader.parse(part(1)).whole, media.whole)
    }

    @Test
    fun `knows whether it is live`() {
        assertTrue(info(""""is_live": true""").isLive)
        assertFalse(info(""""is_live": false""").isLive)
        assertFalse(info(""""is_live": null""").isLive)
        assertFalse(info(""""title": "T"""").isLive)
    }

    @Test
    fun `without a length and a size there is no end`() {
        val radio = """"format_id": "mpeg", "ext": "mp3", "vcodec": "none", "acodec": "mp3""""
        fun isEndless(
            fields: String = radio,
            total: String = "NA|NA|NA|NA",
            stream: String = "mpeg",
        ): Boolean {
            val line = ProgressParser.parse("selkie-transfer|$stream|downloading|9|$total|NA|NA")
            val media = """{"info":{"id": "1", $fields},"post":{},"formats":[]}"""
            return MediaInfoReader.parse(media).isEndless(line as ProgressLine.Transfer)
        }

        assertTrue(isEndless())
        assertFalse("The server knows its size", isEndless(total = "9000|NA|NA|NA"))
        assertFalse("It is in fragments", isEndless(total = "NA|NA|1|8"))
        assertFalse("The website knows its length", isEndless("$radio, \"duration\": 60"))
        assertFalse("The website knows its size", isEndless("$radio, \"filesize_approx\": 9000"))
        assertFalse("Everybody knows it already", isEndless("$radio, \"is_live\": true"))
        assertFalse("These are only its subtitles", isEndless(stream = "NA"))
        assertFalse("A picture has an end", isEndless(""""format_id": "mpeg", "ext": "jpg""""))
    }

    @Test
    fun `a file about which nothing is known counts as a video`() {
        val media = MediaInfoReader.parse(part(1))

        assertFalse(media.info.isAudioOnly)
        assertNull(media.info.size)
        assertNull(media.info.duration)
    }

    @Test
    fun `a song is recognized by its extension if the codecs are not known`() {
        assertTrue(info(""""format_id": "0", "ext": "mp3"""").isAudioOnly)
        assertTrue(info(""""format_id": "0", "ext": "webm", "vcodec": "none"""").isAudioOnly)
    }

    @Test
    fun `nobody has to read how yt-dlp calls a file that it does not know`() {
        val stream = info(""""format_id": "0", "ext": "unknown_video"""").streams.single()

        assertEquals("", stream.extension)
        assertTrue(stream.hasVideo)
    }

    @Test
    fun `numbers can have decimals or be text`() {
        val info =
            info(
                """"duration": 61.6, "format_id": "0", "ext": "mp4", "width": 320.0, """ +
                    """"height": "180", "filesize": null, "filesize_approx": 1234.56""",
            )

        assertEquals(62, info.duration)
        assertEquals(320, info.streams.single().width)
        assertEquals(180, info.streams.single().height)
        assertEquals(1234L, info.size)
    }

    @Test
    fun `it knows which sizes are only an estimate`() {
        val approximate = "\"format_id\": \"0\", \"filesize_approx\": 9000"

        assertTrue(info(approximate).streams.single().isEstimate)
        assertFalse(info("$approximate, \"filesize\": 8000").streams.single().isEstimate)
        assertFalse(info("\"format_id\": \"0\"").streams.single().isEstimate)
    }

    @Test
    fun `empty values are as good as missing ones`() {
        val info = info(""""title": "T", "uploader": null, "channel": null, "thumbnail": null""")

        assertEquals("", info.uploader)
        assertEquals("", info.thumbnailUrl)
    }

    @Test
    fun `a number instead of the name of the uploader does no harm`() {
        // yt-dlp makes a text only out of the ID of the video itself.
        val info = info(""""title": "T", "uploader_id": 123""")

        assertEquals("T", info.title)
        assertEquals("123", info.uploader)
    }

    @Test
    fun `waits for a line that is not complete yet`() {
        val file = folder.newFile()
        assertNull(MediaInfoReader.read(file, 1))

        file.writeText(merged.take(100))
        assertNull(MediaInfoReader.read(file, 1))

        file.writeText(part(1) + "\n" + part(2) + "\n")
        assertEquals("two-2", MediaInfoReader.read(file, 2)?.info?.id)
        assertNull(MediaInfoReader.read(file, 3))
    }
}
