package app.brokoli5191.selkie.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeNamesTest {
    private fun namesFor(vararg paths: String, taken: Set<String> = emptySet()): List<String> =
        freeNames(paths.asList(), taken::contains)

    @Test
    fun `names that are free stay as they are`() =
        assertEquals(
            listOf("Clip.mp4", "Clip.en.vtt", "Other/Clip.mp4"),
            namesFor("Clip.mp4", "Clip.en.vtt", "Other/Clip.mp4"),
        )

    @Test
    fun `the first free number is used`() =
        assertEquals(
            listOf("Clip (3).mp4"),
            namesFor("Clip.mp4", taken = setOf("Clip.mp4", "Clip (1).mp4", "Clip (2).mp4")),
        )

    @Test
    fun `subtitles get the same number as their video`() =
        assertEquals(
            listOf("Clip (1).mp4", "Clip (1).en.vtt", "Clip (1).de-AT.vtt"),
            namesFor("Clip.mp4", "Clip.en.vtt", "Clip.de-AT.vtt", taken = setOf("Clip.mp4")),
        )

    @Test
    fun `old subtitles count as well`() =
        assertEquals(
            listOf("Clip (2).mp4", "Clip (2).en.vtt"),
            namesFor(
                "Clip.mp4",
                "Clip.en.vtt",
                taken = setOf("Clip.en.vtt", "Clip (1).mp4"),
            ),
        )

    @Test
    fun `files that differ only in the extension stay together`() =
        assertEquals(
            listOf("Clip (1).mp4", "Clip (1).webm"),
            namesFor("Clip.mp4", "Clip.webm", taken = setOf("Clip.webm")),
        )

    @Test
    fun `other videos keep their name`() =
        assertEquals(
            listOf("Clip (1).mp4", "Clip 2.mp4", "Clipping.mp4"),
            namesFor("Clip.mp4", "Clip 2.mp4", "Clipping.mp4", taken = setOf("Clip.mp4")),
        )

    @Test
    fun `a video is no companion although its name begins like that of another`() =
        assertEquals(
            listOf("Vol. 1 (1).mp4", "Vol. 1.5.mp4"),
            namesFor("Vol. 1.mp4", "Vol. 1.5.mp4", taken = setOf("Vol. 1.mp4")),
        )

    @Test
    fun `two files never get the same name`() {
        val names = namesFor("Clip.mp4", "Clip (1).mp4", taken = setOf("Clip.mp4"))

        assertEquals("$names", 2, names.toSet().size)
    }

    @Test
    fun `folders may contain dots`() =
        assertEquals(
            listOf("example.com/Mr. X/README (1)", "example.com/Mr. X/Clip (1).mp4"),
            namesFor(
                "example.com/Mr. X/README",
                "example.com/Mr. X/Clip.mp4",
                taken = setOf("example.com/Mr. X/README", "example.com/Mr. X/Clip.mp4"),
            ),
        )

    @Test
    fun `the dot of a hidden file is no extension`() =
        assertEquals(listOf(".Clip (1)"), namesFor(".Clip", taken = setOf(".Clip")))

    // yt-dlp appends .part while it downloads, so a finished name has 250 bytes at most.
    @Test
    fun `the longest name has room for a number`() {
        val name = "ä".repeat(123) + ".mp4"

        val new = namesFor(name, taken = setOf(name)).single()

        assertEquals(250, name.encodeToByteArray().size)
        assertTrue(new.encodeToByteArray().size <= 255)
    }
}
