package app.brokoli5191.selkie.download

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadArchiveTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var file: File
    private lateinit var archive: DownloadArchive

    @Before
    fun setUp() {
        file = File(folder.root, "archive.txt")
        archive = DownloadArchive(file)
    }

    private fun entries(vararg lines: String) = lines.map(::ArchiveEntry)

    /** Opens the file for each line, as yt-dlp does. */
    private fun append(line: String) =
        FileOutputStream(file, true).use { it.write("$line\n".toByteArray()) }

    /** What yt-dlp takes for downloaded. */
    private fun known(): Set<String> = file.readLines().map(String::trim).toSet() - ""

    @Test
    fun `without a file there is nothing`() = runTest {
        assertEquals(entries(), archive.entries())
        archive.remove(entries("youtube a"))
        assertFalse(file.exists())
    }

    @Test
    fun `the latest entry comes first, and every one only once`() = runTest {
        file.writeText("youtube a\nvimeo 1\n\n   \nyoutube a\r\nsoundcloud 7")

        assertEquals(entries("soundcloud 7", "youtube a", "vimeo 1"), archive.entries())
    }

    @Test
    fun `an entry knows its website`() {
        val entry = ArchiveEntry("youtube dQw4w9WgXcQ")

        assertEquals("youtube", entry.website)
        assertEquals("dQw4w9WgXcQ", entry.mediaId)
    }

    @Test
    fun `removing one leaves the others where they are`() = runTest {
        file.writeText("youtube a\nyoutube ab\nyoutube a\nvimeo é\n")
        val size = file.length()

        archive.remove(entries("youtube a"))

        assertEquals(entries("vimeo é", "youtube ab"), archive.entries())
        assertEquals(setOf("youtube ab", "vimeo é"), known())
        assertEquals(size, file.length())
    }

    @Test
    fun `nothing is left of the file when nothing is left in it`() = runTest {
        file.writeText("youtube a\nvimeo 1\n")

        archive.remove(archive.entries())

        assertEquals(0L, file.length())
        assertEquals(entries(), archive.entries())
    }

    @Test
    fun `what has come since somebody looked is not removed`() = runTest {
        file.writeText("youtube a\nvimeo 1\n")
        val seen = archive.entries()
        append("youtube new")

        archive.remove(seen)

        assertEquals(entries("youtube new"), archive.entries())
    }

    @Test
    fun `a last line without an end does not swallow the next one`() = runTest {
        file.writeText("youtube a\nyoutube b")

        archive.remove(entries("youtube b"))
        append("youtube c")

        assertEquals(setOf("youtube a", "youtube c"), known())
    }

    @Test
    fun `what comes from somewhere else is there once`() = runTest {
        file.writeText("youtube a\nyoutube b")

        assertEquals(2, archive.add(entries("vimeo 2", "youtube a", "vimeo 1", "vimeo 2")))
        assertEquals(0, archive.add(entries("vimeo 1")))
        append("youtube c")

        assertEquals(
            entries("youtube c", "vimeo 2", "vimeo 1", "youtube b", "youtube a"),
            archive.entries(),
        )
        assertEquals(setOf("youtube a", "youtube b", "youtube c", "vimeo 1", "vimeo 2"), known())
    }

    @Test
    fun `finds entries in a text`() {
        val text =
            """
            youtube a-B_9
              TikTok   7588916452304997635${'\r'}

            generic My holidays 2026
            """
                .trimIndent()

        assertEquals(
            entries("generic My holidays 2026", "tiktok 7588916452304997635", "youtube a-B_9"),
            archiveEntriesIn(text),
        )
    }

    @Test
    fun `the name of a file can stand for an ID`() {
        val lines =
            listOf(
                "archiveorg music-of-russia_a-askaryan/disc1/01.01. Bells Of Rostov.mp3",
                "html5mediaembed My Holiday Trip-1",
                "rtmp Evening News",
            )

        assertEquals(
            entries(*lines.toTypedArray()).asReversed(),
            archiveEntriesIn(lines.joinToString("\n")),
        )
    }

    @Test
    fun `other lines are no entries`() {
        val lines =
            listOf(
                "",
                "youtube",
                "dQw4w9WgXcQ",
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                "https://youtu.be/dQw4w9WgXcQ nice",
                "Have a look at this",
                "Unknown error while reading",
                "# my archive",
            )

        assertEquals(emptyList<ArchiveEntry>(), archiveEntriesIn(lines.joinToString("\n")))
    }

    @Test
    fun `others can take the place of everything`() = runTest {
        file.writeText("youtube a\nyoutube b\nyoutube c\n")

        archive.replaceWith(entries("youtube a", "vimeo 1", "youtube c"))

        assertEquals(entries("youtube a", "vimeo 1", "youtube c"), archive.entries())
        assertEquals(setOf("youtube a", "vimeo 1", "youtube c"), known())

        archive.replaceWith(emptyList())
        assertEquals(0L, file.length())
        archive.replaceWith(entries("youtube d"))
        assertEquals("youtube d\n", file.readText())
    }

    @Test
    fun `nothing changes if there is no way to write`() = runTest {
        val nowhere = DownloadArchive(folder.root.resolve("missing/archive.txt"))

        assertTrue(
            runCatching { nowhere.replaceWith(entries("youtube a")) }.exceptionOrNull()
                is IOException,
        )
        nowhere.replaceWith(emptyList())
        assertEquals(entries(), nowhere.entries())
    }

    @Test
    fun `copes with a very long file`() =
        runTest(timeout = 1.minutes) {
            file.writeText((1..50_000).joinToString("\n", postfix = "\n") { "youtube video$it" })
            assertEquals(ArchiveEntry("youtube video50000"), archive.entries().first())

            archive.remove((1..49_999).map { ArchiveEntry("youtube video$it") })

            assertEquals(entries("youtube video50000"), archive.entries())
        }

    @Test
    fun `yt-dlp can add something at any moment`() = runBlocking {
        val old = (1..500).map { ArchiveEntry("youtube old$it") }
        file.writeText(old.joinToString("\n", postfix = "\n") { it.line })
        val ytDlp = thread { repeat(2_000) { append("youtube new$it") } }

        old.chunked(10).forEach { archive.remove(it) }
        ytDlp.join()

        assertEquals((0 until 2_000).map { "youtube new$it" }.toSet(), known())
        assertTrue(archive.entries().none { it in old })
    }
}
