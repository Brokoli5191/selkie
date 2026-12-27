package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostNamesTest {
    private fun path(
        title: String,
        position: Int = 1,
        siblings: Int = 1,
        id: String = "7240",
        preferences: DownloadPreferences = DownloadPreferences(),
    ): String {
        val info = MediaInfo(id = id, extractor = "TikTok", title = title)
        val part = PostPart(MediaType.Image, "", number = 1, position, siblings)
        return PostNames(info, preferences).pathOf(part)
    }

    @Test
    fun `is named like a video`() {
        assertEquals("Mein Garten [7240]", path("Mein Garten"))
    }

    @Test
    fun `several of a kind are numbered so that they stay in order`() {
        assertEquals("A [7240] 2", path("A", position = 2, siblings = 9))
        assertEquals("A [7240] 02", path("A", position = 2, siblings = 10))
        assertEquals("A [7240] 010", path("A", position = 10, siblings = 120))
    }

    @Test
    fun `follows the settings for names and folders`() {
        assertEquals(
            "A 1",
            path(
                "A",
                1,
                2,
                preferences = DownloadPreferences(outputTemplate = OutputTemplate.TITLE),
            ),
        )
        assertEquals(
            "TikTok/A [7240]",
            path("A", preferences = DownloadPreferences(folderPerWebsite = true)),
        )
        // This one is meant for yt-dlp only.
        assertEquals(
            "A [7240]",
            path("A", preferences = DownloadPreferences(outputTemplate = "%(uploader)s.%(ext)s")),
        )
    }

    @Test
    fun `there are no empty brackets if the website has no ID for a post`() {
        assertEquals("Blue Bay", path("Blue Bay", id = ""))
        assertEquals("Blue Bay 2", path("Blue Bay", position = 2, siblings = 3, id = ""))
    }

    /** The expected names are what yt-dlp 2026.12.12 makes of these titles. */
    @Test
    fun `replaces what a file system does not accept`() {
        assertEquals("1⧸2 ＂best＂ ＊ ＜a＞？ [7240]", path("1/2 \"best\" * <a>?"))
        assertEquals("C：⧹x ｜ y [7240]", path("C:\\x | y"))
        assertEquals("a b [7240]", path("a\nb"))
        assertEquals("hidden [7240]", path("..hidden"))
        assertEquals("_ [7240]", path("..."))
        assertEquals("_ [7240]", path(""))
        assertFalse('/' in path("../../../etc/passwd", id = "../x"))
    }

    @Test
    fun `plain names have only plain characters`() {
        val plain = DownloadPreferences(restrictFilenames = true)

        assertEquals("Uber_Strasse_7 [7240]", path("Über Straße 7!", preferences = plain))
        assertEquals("a_b [7240]", path("a 🍅 b", preferences = plain))
        assertEquals("_ [7240]", path("トマト", preferences = plain))
    }

    @Test
    fun `is never too long for Android`() {
        val long = path("🍅".repeat(300), position = 12, siblings = 300, id = "x".repeat(400))

        assertEquals("🍅".repeat(40) + " [" + "x".repeat(40) + "] 012", long)
        assertTrue(long.encodeToByteArray().size <= 240)
        assertFalse(long, '\uFFFD' in long.encodeToByteArray().decodeToString())
        assertEquals(160, path("a".repeat(500)).substringBefore(" [").length)
    }
}
