package app.brokoli5191.selkie.ui.command

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandTextTest {
    private fun openQuote(command: String) = CommandText(command).openQuote

    // Everything here has been compared with shlex.split(command, comments=True), which yt-dlp
    // uses.
    @Test
    fun `finds nothing wrong with a command that can be split`() {
        listOf(
                "",
                "-x --audio-format mp3",
                """-o "%(title)s.%(ext)s" --exec 'echo "{}"'""",
                """-o "a 'b" 'c "d'""",
                """-o "a \" b"""",
                """-o "a \\"""",
                """-o 'a\'""",
                """-o it\'s""",
                """-o \"a""",
                "-x # don't",
                "-x a#\"b\n-k",
                "-o \"two\nlines\"",
            )
            .forEach { assertNull(it, openQuote(it)) }
    }

    @Test
    fun `finds the quote that nothing closes`() {
        assertEquals(3, openQuote("""-o "%(title)s.%(ext)s"""))
        assertEquals(3, openQuote("""-o 'a "b" c"""))
        // The first two belong together, so it is the last one.
        assertEquals(13, openQuote("""-o "a -S "ext""""))
        assertEquals(3, openQuote("""-o "a \""""))
        assertEquals(7, openQuote("""-o 'a\''"""))
        assertEquals(12, openQuote("-x # don't\n-'k"))
        assertEquals(3, openQuote("-o \"a # b"))
    }

    @Test
    fun `takes a command from a shell`() {
        assertEquals("-x", "yt-dlp -x".tidied())
        assertEquals("-x", "  \$ yt-dlp -x\n".tidied())
        assertEquals("-x", "yt-dlp.exe\n-x".tidied())
        assertEquals("", "yt-dlp".tidied())
        assertEquals("yt-dlp-plugin", "yt-dlp-plugin".tidied())
    }

    @Test
    fun `keeps the lines but not what joins them`() {
        assertEquals("-x \n--audio-format mp3", "-x \\\n--audio-format mp3".tidied())
        assertEquals("-x \n-k", "yt-dlp -x \\\r\n-k \\".tidied())
        // Here it is the last character of a text, and here it stands for itself.
        assertEquals("-o \"a \\\nb\"", "-o \"a \\\nb\"".tidied())
        assertEquals("-o 'a\\'", "-o 'a\\'".tidied())
        assertEquals("-o a\\\\\n-k", "-o a\\\\\n-k".tidied())
        assertEquals("-x # a \\\n-k", "-x # a \\\n-k".tidied())
    }

    @Test
    fun `shows the first line that says something`() {
        assertEquals("-x --audio-format mp3", "\n  -x --audio-format mp3 \n-k".firstLine)
        assertEquals("", " \n".firstLine)
    }

    /** @param text with `|` where the cursor is, or two of them around what is selected */
    private fun field(text: String): TextFieldState {
        val start = text.indexOf('|')
        val end = text.lastIndexOf('|')
        return TextFieldState(
            text.replace("|", ""),
            TextRange(start, if (end == start) start else end - 1),
        )
    }

    private fun assertField(expected: String, state: TextFieldState) {
        val text = StringBuilder(state.text)
        assertEquals(state.selection.toString(), true, state.selection.collapsed)
        assertEquals(expected, text.insert(state.selection.start, '|').toString())
    }

    private fun assertOption(before: String, expected: String, option: String = "-k") {
        assertField(expected, field(before).apply { insertOption(option) })
    }

    @Test
    fun `an option gets its space`() {
        assertOption("|", "-k |")
        assertOption("-x|", "-x -k |")
        assertOption("-x |", "-x -k |")
        assertOption("-x\n|", "-x\n-k |")
        assertOption("|-x", "-k |-x")
        assertOption("-x| --no-mtime", "-x -k| --no-mtime")
        assertOption("-x --no|-mtime", "-x --no -k |-mtime")
    }

    @Test
    fun `an option takes the place of what is selected`() {
        assertOption("-x |--no-mtime| -F", "-x -k| -F")
        assertOption("|-x|", "-k |")
    }

    @Test
    fun `between quotes it is a part of the text`() {
        assertOption(
            before = """-o "%(title)s|.%(ext)s"""",
            expected = """-o "%(title)s%(id)s|.%(ext)s"""",
            option = "%(id)s",
        )
        assertOption("""-o "a" |-x""", """-o "a" -k |-x""")
    }

    @Test
    fun `a text from the clipboard stays as it is`() {
        val state = field("-o |a|b")
        state.insert("\"c d\"")
        assertField("-o \"c d\"|b", state)
    }
}
