package app.brokoli5191.selkie.ui.format

import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.YtDlpJson
import app.brokoli5191.selkie.ui.format.FormatSamples.picture
import app.brokoli5191.selkie.ui.format.FormatSamples.sound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatOptionTest {
    private fun Format.option() = toOption()!!

    @Test
    fun `tells what is in a format`() {
        assertEquals(FormatParts.VideoOnly, picture("137", 1080, "avc1").toOption()?.parts)
        assertEquals(FormatParts.SoundOnly, sound("140", 128.0, "mp4a").toOption()?.parts)
        assertEquals(FormatParts.VideoWithSound, FormatSamples.both("18", 360).toOption()?.parts)
    }

    @Test
    fun `reads what yt-dlp writes about a format`() {
        val picture =
            """{"format_id": "701", "url": "https://cdn.example.com/701", "ext": "mp4",
                "vcodec": "av01.0.13M.10.0.110.09.16.09.0", "acodec": "none", "width": 3840,
                "height": 2160, "fps": 60, "tbr": 18063.2, "filesize": 1703441031,
                "format_note": "2160p60 HDR", "language": null, "language_preference": -1}"""
        val sound =
            """{"format_id": "251-1", "url": "https://cdn.example.com/251", "ext": "webm",
                "vcodec": "none", "acodec": "opus", "width": null, "height": null, "fps": null,
                "tbr": 130.566, "filesize": null, "filesize_approx": 12345678.4,
                "format_note": "German original (default), medium", "language": "de-DE",
                "language_preference": 10}"""

        with(YtDlpJson.decodeFromString<Format>(picture).option()) {
            assertEquals("2160p60", resolution)
            assertEquals(listOf("AV1"), codecs)
            assertEquals(listOf("HDR"), notes)
            assertNull(spoken)
        }
        with(YtDlpJson.decodeFromString<Format>(sound).option()) {
            assertEquals(131, bitrate)
            assertEquals("de-DE", spoken)
            assertEquals(10.0, format.languagePreference)
            assertTrue(isOriginal)
            assertEquals(listOf("medium"), notesWithoutLanguage)
        }
    }

    @Test
    fun `storyboards are no formats`() {
        assertNull(FormatSamples.storyboard.toOption())
    }

    @Test
    fun `a format without an ID cannot be asked for`() {
        assertNull(picture("", 1080, "avc1").toOption())
        assertNull(Format(ext = "mp4").toOption())
    }

    @Test
    fun `if a website says nothing about codecs there can be everything in it`() {
        val option = Format("hd", ext = "mp4").option()

        assertEquals(FormatParts.VideoWithSound, option.parts)
        assertEquals(emptyList<String>(), option.codecs)
        assertNull(option.resolution)
        assertEquals("hd", option.name)
        assertEquals("MP4", Format("0", ext = "mp4").option().name)
    }

    @Test
    fun `the resolution says when there are more pictures per second than usual`() {
        assertEquals("1080p60", picture("299", 1080, "avc1", fps = 60).option().resolution)
        assertEquals("1080p", picture("137", 1080, "avc1", fps = 30).option().resolution)
        assertEquals("1080p", picture("137", 1080, "avc1", fps = 24).option().resolution)
        assertEquals(8, picture("597", 144, "avc1", fps = 8).option().slowFrames)
        assertNull(picture("137", 1080, "avc1", fps = 25).option().slowFrames)
    }

    @Test
    fun `a video that is higher than wide is named after its width`() {
        val portrait = picture("0", 1920, "avc1").copy(width = 1080.0)

        assertEquals("1080p", portrait.option().resolution)
    }

    @Test
    fun `notes do not repeat the resolution`() {
        assertEquals(emptyList<String>(), picture("137", 1080, "avc1").option().notes)
        assertEquals(
            listOf("HDR", "Premium"),
            picture("701", 2160, "av01", note = "2160p60 HDR, Premium").option().notes,
        )
        // It is the only thing that is known about the resolution.
        val unknown = Format("a", ext = "mp4", note = "720p")
        assertEquals(listOf("720p"), unknown.option().notes)
    }

    @Test
    fun `tells the original sound from dubbed ones`() {
        val original =
            sound("1", 128.0, "mp4a", note = "English original (default), low", language = "en-US")
        val dubbed = sound("2", 128.0, "mp4a", note = "German, low", language = "de-DE")
        val described =
            sound("3", 128.0, "mp4a", note = "English descriptive, low", language = "en-US-desc")

        assertTrue(original.option().isOriginal)
        assertFalse(dubbed.option().isOriginal)
        assertTrue(described.option().isDescription)
        assertEquals("en-US", described.option().spoken)
        assertEquals(listOf("low"), original.option().notesWithoutLanguage)
        assertEquals(listOf("low"), dubbed.option().notesWithoutLanguage)
    }

    @Test
    fun `knows the second version of a sound for bad speakers`() {
        assertTrue(sound("251-drc", 130.0, "opus", note = "medium, DRC").option().isEvenedOut)
        assertFalse(sound("251", 130.0, "opus", note = "medium").option().isEvenedOut)
    }
}
