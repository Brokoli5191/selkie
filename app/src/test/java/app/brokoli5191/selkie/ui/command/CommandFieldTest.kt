package app.brokoli5191.selkie.ui.command

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

class CommandFieldTest {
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

    // yt-dlp would never see it there.
    @Test
    fun `below a comment it gets a line of its own`() {
        assertOption("-x # best|", "-x # best\n-k|")
        assertOption("-x # b|es|t\n--no-mtime", "-x # best\n-k|\n--no-mtime")
        assertOption("-x # best\n|", "-x # best\n-k |")
    }

    @Test
    fun `a text from the clipboard stays as it is`() {
        val state = field("-o |a|b")
        state.insert("\"c d\"")
        assertField("-o \"c d\"|b", state)
    }
}
