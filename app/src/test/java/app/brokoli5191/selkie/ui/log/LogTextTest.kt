package app.brokoli5191.selkie.ui.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LogTextTest {
    private fun lines(numbers: IntRange) = numbers.map { "line $it" }

    @Test
    fun `a row keeps its number while the log grows`() {
        val before = LogText(lines(1..3))
        val after = before.changedTo(lines(1..5))

        assertEquals(0, after.first)
        assertEquals(lines(1..5), after.rows)
    }

    @Test
    fun `a row keeps its number when others vanish at the beginning`() {
        val after = LogText(lines(1..5)).changedTo(lines(3..6))

        assertEquals(2, after.first)
        assertEquals("line 3", after.rows.first())
        assertEquals(4, after.changedTo(lines(5..9)).first)
    }

    @Test
    fun `nothing changes if nothing was printed`() {
        val before = LogText(lines(1..3))

        assertSame(before, before.changedTo(lines(1..3)))
    }

    @Test
    fun `another log has none of the old rows`() {
        val after = LogText(lines(1..3)).changedTo(listOf("Another attempt"))

        assertEquals(3, after.first)
        assertEquals(listOf("Another attempt"), after.rows)
    }

    @Test
    fun `the same line again and again is no problem`() {
        val before = LogText(List(2_000) { "again" } + "end")
        val after = before.changedTo(List(1_998) { "again" } + "end" + "and" + "on")

        assertEquals(2, after.first)
    }

    @Test
    fun `a very long line gets several rows but stays one line`() {
        val long = "x".repeat(4_500)
        val text = LogText(listOf("short", long, "short"))

        assertEquals(listOf(5, 2_000, 2_000, 500, 5), text.rows.map(String::length))
        assertEquals(long, text.lines[1])
    }

    @Test
    fun `a text that is too long loses its middle`() {
        assertEquals("line 1\nline 2", lines(1..2).toText(max = 13))

        val short = lines(1..100).toText(max = 20)

        assertEquals("line 1\nlin\n…\n9\nline 100", short)
    }

    @Test
    fun `finds errors`() {
        listOf(
                "ERROR: [youtube] 1: Video unavailable",
                "yt-dlp: error: no such option: --foo",
                "[instagram][error] HttpError: '404 Not Found' for 'https://example.com/1'",
                "ModuleNotFoundError: No module named 'yt_dlp'",
                "yt_dlp.utils.DownloadError: ERROR: [generic] None",
                "KeyboardInterruptError",
            )
            .forEach { assertEquals(it, LogKind.Error, kindOf(it)) }
    }

    @Test
    fun `finds warnings`() {
        listOf(
                "WARNING: [youtube] 1: Some formats are missing",
                "[download][warning] File size smaller than allowed minimum",
            )
            .forEach { assertEquals(it, LogKind.Warning, kindOf(it)) }
    }

    @Test
    fun `everything else is neither`() {
        listOf(
                "",
                "[youtube] Extracting URL: https://example.com/ERROR: 1",
                "[download] Destination: WARNING: this video [1].mp4",
                "[info] An Error: what it means and what it does not",
                "    raise ExtractorError(message)",
                "[instagram][info] No errors",
            )
            .forEach { assertEquals(it, LogKind.Other, kindOf(it)) }
    }

    @Test
    fun `a line of a million characters is looked through at once`() {
        val start = System.nanoTime()
        LogText(listOf("a".repeat(1_000_000))).rows.forEach(::kindOf)

        assertTrue(System.nanoTime() - start < 2_000_000_000)
    }
}
