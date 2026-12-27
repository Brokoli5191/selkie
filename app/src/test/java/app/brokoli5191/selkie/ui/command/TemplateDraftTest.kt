package app.brokoli5191.selkie.ui.command

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.brokoli5191.selkie.database.objects.CommandTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateDraftTest {
    private fun draftOf(template: CommandTemplate) =
        TemplateDraft(template, TextFieldState(template.name), TextFieldState(template.template))

    private val songs = draftOf(CommandTemplate(1, "Songs", "-x\n"))
    private val new = draftOf(CommandTemplate(0, "", ""))

    private fun TextFieldState.write(text: String) = setTextAndPlaceCursorAtEnd(text)

    @Test
    fun `a space at the end is no change`() {
        songs.name.write("Songs ")
        assertFalse(songs.isChanged)

        songs.command.write("-x -k")
        assertTrue(songs.isChanged)

        songs.command.write("-x")
        assertFalse(songs.isChanged)
    }

    @Test
    fun `only somebody who wants to save hears about problems`() {
        assertFalse(new.isNameMissing)
        assertNull(new.commandProblem)

        assertFalse(new.check())

        assertTrue(new.isNameMissing)
        assertEquals(CommandProblem.Missing, new.commandProblem)
    }

    @Test
    fun `a problem goes as soon as it is solved`() {
        new.check()

        new.name.write("New")
        assertFalse(new.isNameMissing)
        new.command.write("-o \"a")
        assertEquals(CommandProblem.OpenQuote("\"a"), new.commandProblem)
        new.command.write("-o \"a\"")
        assertNull(new.commandProblem)

        assertTrue(new.check())
    }

    @Test
    fun `the name of the program is no command`() {
        assertEquals(CommandProblem.Missing, problemOf("yt-dlp"))
        assertEquals(CommandProblem.Missing, problemOf(" \n"))
        assertNull(problemOf("yt-dlp -x"))
    }

    @Test
    fun `names the line with the quote but not more of it than fits`() {
        assertEquals(
            CommandProblem.OpenQuote("'%(title)s [%(id)s].%(ex…"),
            problemOf("-x\n-o '%(title)s [%(id)s].%(ext)s\n-k"),
        )
        assertEquals(CommandProblem.OpenQuote("'a"), problemOf("-o 'a\n-k"))
    }
}
