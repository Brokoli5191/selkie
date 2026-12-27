package app.brokoli5191.selkie.ui.command

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Insets
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.ui.navigation.RecordingNavigator
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TemplatePageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val process by lazy { StateRestorationTester(compose) }
    private val songs = CommandTemplate(1, "Songs", "-x --no-mtime")
    private val commands = FakeCommandDao(songs)
    private val navigator = RecordingNavigator()

    @Before fun addShortcut() = runBlocking { commands.add(OptionShortcut(option = "-k")) }

    private fun open(id: Int) {
        process.setContent {
            SelkieTheme(selkieColors(isDark = false)) {
                TemplatePage(id, navigator, remember { TemplateViewModel(id, commands) })
            }
        }
    }

    private fun templates() = runBlocking { commands.templates().first() }

    private fun timesBack() = compose.runOnIdle { navigator.timesBack }

    private fun field(label: String): SemanticsNodeInteraction =
        compose.onNode(hasSetTextAction() and hasText(label))

    private fun save() = compose.onNodeWithText("Save").performClick()

    @Test
    fun `a new template is saved`() {
        open(0)
        field("Name").performTextInput("Best sound")
        field("Command").performTextInput("-f ba")
        save()

        assertEquals(listOf(songs, CommandTemplate(2, "Best sound", "-f ba")), templates())
        assertEquals(1, timesBack())
    }

    @Test
    fun `problems stand at the field until they are solved`() {
        open(0)
        compose.onNodeWithText("Give the template a name").assertDoesNotExist()
        save()

        field("Name").assertIsFocused()
        compose.onNodeWithText("Give the template a name").assertExists()
        compose.onNodeWithText("Write at least one option").assertExists()

        field("Name").performTextInput("New")
        compose.onNodeWithText("Give the template a name").assertDoesNotExist()
        field("Command").performTextInput("-o \"%(title)s")
        save()

        field("Command").assertIsFocused()
        compose.onNodeWithText("This quote is never closed: \"%(title)s").assertExists()
        assertEquals(listOf(songs), templates())
        assertEquals(0, timesBack())
    }

    @Test
    fun `a shortcut goes where the cursor is`() {
        open(1)
        field("Command").performTextInputSelection(TextRange(2))
        compose.onNodeWithText("-k").performScrollTo().performClick()

        field("Command").assertTextContains("-x -k --no-mtime")
    }

    @Test
    fun `pastes in place of what is selected`() {
        open(1)
        field("Command").performTextInputSelection(TextRange(3, 13))
        compose.onNodeWithText("Paste").performScrollTo().performClick()
        compose.waitUntil { compose.hasMessage("There is no text in the clipboard") }
        field("Command").assertTextContains("-x --no-mtime")

        val clipboard =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService<ClipboardManager>()!!
        clipboard.setPrimaryClip(ClipData.newPlainText(null, "--audio-format mp3"))
        compose.onNodeWithText("Paste").performClick()
        compose.waitUntil { compose.hasMessage("-x --audio-format mp3") }
    }

    @Test
    fun `the main button never covers the line with the cursor`() {
        val lines = List(60) { "--sub-langs $it" }.joinToString("\n")
        runBlocking { commands.save(songs.copy(template = lines)) }
        open(1)
        field("Command").requestFocus()
        val button = topOfButton()
        assertTrue(cursor().bottom <= button)

        showKeyboard()
        assertTrue(topOfButton() < button)
        val line = cursor()
        assertTrue(line.bottom <= topOfButton())
        assertTrue(line.top >= field("Command").fetchSemanticsNode().boundsInRoot.top)

        // The page stays where it is while somebody writes.
        field("Command").performTextInput("a")
        assertEquals(line.top, cursor().top)
    }

    private fun topOfButton() = compose.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot.top

    /** Where it is on the screen. The text of a field begins where its label ends. */
    private fun cursor(): Rect {
        val field = field("Command")
        val label = compose.onNodeWithText("Command", useUnmergedTree = true).fetchSemanticsNode()
        val selection = field.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        val text = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(text) }
        return text
            .single()
            .getCursorRect(selection.end)
            .translate(0f, label.positionInRoot.y + label.size.height)
    }

    private fun showKeyboard() {
        val insets =
            WindowInsets.Builder()
                .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, 900))
                .setVisible(WindowInsets.Type.ime(), true)
                .build()
        compose.runOnUiThread {
            compose.activity.enableEdgeToEdge()
            compose.activity.window.decorView.run {
                setOnApplyWindowInsetsListener { _, _ -> insets }
                requestApplyInsets()
            }
        }
    }

    @Test
    fun `nobody has to confirm leaving without a change`() {
        open(1)
        compose.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, timesBack())
    }

    @Test
    fun `asks before a change is lost`() {
        open(1)
        field("Name").performTextReplacement("Music")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Discard changes?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0, timesBack())

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Discard").performClick()

        assertEquals(1, timesBack())
        assertEquals(listOf(songs), templates())
    }

    @Test
    fun `asks before it deletes`() {
        open(1)
        compose.onNodeWithContentDescription("Delete").performClick()
        assertEquals(listOf(songs), templates())
        compose.onNodeWithText("Delete").performClick()

        assertEquals(emptyList<CommandTemplate>(), templates())
        assertEquals(1, timesBack())
    }

    @Test
    fun `what is written survives the end of the process`() {
        open(1)
        field("Name").performTextReplacement("Music")
        field("Command").performTextInputSelection(TextRange(2))
        field("Command").performTextInput(" -o \"")
        save()

        process.emulateSavedInstanceStateRestore()

        field("Name").assertTextContains("Music")
        field("Command").assertTextContains("-x -o \" --no-mtime")
        compose.onNodeWithText("This quote is never closed: \" --no-mtime").assertExists()

        // It is still the same template, and the cursor is where it was.
        field("Command").performTextInput("a\"")
        save()
        assertEquals(listOf(CommandTemplate(1, "Music", "-x -o \"a\" --no-mtime")), templates())
    }
}
