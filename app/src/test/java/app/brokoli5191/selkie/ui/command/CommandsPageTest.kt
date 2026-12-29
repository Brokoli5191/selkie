package app.brokoli5191.selkie.ui.command

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.backup.SealBackup
import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.RecordingNavigator
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// High enough that no row is behind the main action.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+h1600dp")
class CommandsPageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val songs = CommandTemplate(1, "Songs", "-x --audio-format mp3\n--no-mtime")
    private val covers = CommandTemplate(2, "Covers", "--write-thumbnail")
    private val settings = fakeSettings().also { it[Behavior.Commands] = true }
    private val navigator = RecordingNavigator()
    private lateinit var commands: FakeCommandDao

    private fun show(vararg templates: CommandTemplate) {
        commands = FakeCommandDao(*templates)
        val viewModel = CommandsViewModel(commands)
        compose.setContent {
            SelkieTheme(selkieColors(isDark = false)) {
                CommandsPage(navigator, viewModel, settings)
            }
        }
    }

    private fun templates() = runBlocking { commands.templates().first() }

    private fun shortcuts() = runBlocking { commands.shortcuts().first() }.map { it.option }

    private val clipboard
        get() = compose.activity.getSystemService<ClipboardManager>()!!

    private fun find(text: String) = compose.run {
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        onNodeWithText(text)
    }

    @Test
    fun `there is only the switch until somebody turns it on`() {
        settings[Behavior.Commands] = false
        show(songs)
        compose.onNodeWithText("Songs").assertDoesNotExist()
        compose.onNodeWithText("New template").assertDoesNotExist()

        compose
            .onNodeWithText("Use your own yt-dlp commands")
            .assertIsOff()
            .performClick()
            .assertIsOn()

        assertTrue(settings[Behavior.Commands])
        find("Songs").assertExists()
    }

    @Test
    fun `leads to the options of yt-dlp`() {
        show()
        compose.onNodeWithText("All options of yt-dlp").performClick()

        val intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://github.com/yt-dlp/yt-dlp#usage-and-options", intent.dataString)
    }

    @Test
    fun `a tap opens a template or a new one`() {
        show(songs, covers)
        find("-x --audio-format mp3").performClick()
        compose.onNodeWithText("New template").performClick()

        assertEquals(listOf<Route>(Route.Template(1), Route.Template(0)), navigator.opened)
    }

    @Test
    fun `one template is suggested first`() {
        show(songs, covers)
        compose.onNodeWithText("Suggested first").performClick()
        compose.onNode(hasText("Covers") and hasAnyAncestor(isDialog())).performClick()

        assertEquals(2, settings[Behavior.Template])
    }

    @Test
    fun `selects with a long press and deletes several`() {
        show(songs, covers, CommandTemplate(3, "Best sound", "-f ba"))
        find("--write-thumbnail").performTouchInput { longClick() }
        compose.onNodeWithText("1 selected").assertExists()
        find("-f ba").performClick().assertIsOn()
        find("-x --audio-format mp3").performClick().assertIsOn().performClick().assertIsOff()
        assertEquals(emptyList<Route>(), navigator.opened)

        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Delete 2 templates?").assertExists()
        assertEquals(3, templates().size)
        compose.onNodeWithText("Delete").performClick()

        assertEquals(listOf(songs), templates())
        compose.onNodeWithContentDescription("Delete").assertDoesNotExist()
    }

    @Test
    fun `nothing but the templates counts while some are selected`() {
        show(songs, covers)
        val others = listOf("Suggested first", "All options of yt-dlp", "Add shortcut")
        others.forEach { find(it).assertIsEnabled() }

        find("--write-thumbnail").performTouchInput { longClick() }

        others.forEach { find(it).assertIsNotEnabled() }
    }

    @Test
    fun `exports what is selected`() {
        show(songs, covers)
        find("--write-thumbnail").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Select all").performClick()
        compose.onNodeWithContentDescription("Copy templates").performClick()

        val clip = clipboard.primaryClip!!
        val text = clip.getItemAt(0).text.toString()
        assertEquals(listOf(songs, covers), SealBackup.read(text)?.templates)
        // There can be a password in it, and Android shows a preview of what was copied.
        assertTrue(clip.description.extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
        compose.onNodeWithContentDescription("Copy templates").assertDoesNotExist()
    }

    @Test
    fun `going back ends the selection first`() {
        show(songs)
        repeat(2) {
            find("Songs").performTouchInput { longClick() }
            if (it == 0) compose.onNodeWithContentDescription("End selection").performClick()
            else compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithContentDescription("Delete").assertDoesNotExist()
        }
        assertEquals(0, navigator.timesBack)

        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, navigator.timesBack)
    }

    @Test
    fun `nothing is selected that nobody sees`() {
        show(songs)
        find("Songs").performTouchInput { longClick() }
        compose.runOnIdle { settings[Behavior.Commands] = false }

        compose.onNodeWithContentDescription("Delete").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, navigator.timesBack)
    }

    @Test
    fun `the example becomes a template with a tap`() {
        show()
        find("Use this template").performClick()

        assertEquals(
            listOf(CommandTemplate(1, "Sound as WAV", "--extract-audio --audio-format wav")),
            templates(),
        )
        compose.onNodeWithText("For example").assertDoesNotExist()
    }

    @Test
    fun `says how much it has imported`() {
        show(songs)
        val backup =
            SealBackup(listOf(songs, covers, covers.copy(name = "Pictures")), listOf(shortcut))
        clipboard.setPrimaryClip(ClipData.newPlainText(null, backup.write()))
        find("Import from clipboard").performClick()

        compose.waitUntil { compose.hasMessage("2 templates and 1 shortcut added") }
        assertEquals(listOf("Songs", "Covers", "Pictures"), templates().map { it.name })
        assertEquals(listOf("-k"), shortcuts())
    }

    @Test
    fun `says if there is nothing to import`() {
        show(songs)
        find("Import from clipboard").performClick()

        compose.waitUntil { compose.hasMessage("There are no templates in the clipboard") }
    }

    @Test
    fun `adds a shortcut only once`() {
        show(songs)
        find("Add shortcut").performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        val field = compose.onNode(hasSetTextAction())
        field.performTextInput("-k")
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf("-k"), shortcuts())

        find("Add shortcut").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("-k")
        compose.onNodeWithText("You already have this shortcut").assertExists()
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun `a removed shortcut can come back`() {
        show(songs)
        runBlocking { commands.add(shortcut) }
        compose
            .onNode(hasScrollToNodeAction())
            .performScrollToNode(hasContentDescription("Remove -k"))
        compose.onNodeWithContentDescription("Remove -k").performClick()
        assertEquals(emptyList<String>(), shortcuts())

        compose.onNodeWithText("Undo").performClick()
        assertEquals(listOf("-k"), shortcuts())
    }

    private val shortcut = OptionShortcut(1, "-k")
}
