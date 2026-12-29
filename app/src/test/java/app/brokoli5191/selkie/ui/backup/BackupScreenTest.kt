package app.brokoli5191.selkie.ui.backup

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.brokoli5191.selkie.backup.BackupSummary
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.settings.writingTo
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// High enough that no row is behind the buttons.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+h1600dp")
class BackupScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = fakeSettings()
    private val calls = mutableListOf<String>()

    private val full =
        BackupSummary(templates = 2, shortcuts = 1, links = 3, downloads = 214, websites = 2)

    private fun show(state: BackupState = BackupState(full)) {
        compose.setContent {
            SelkieTheme { BackupScreen(settings, state, writingTo(calls), SnackbarHostState()) }
        }
    }

    private fun row(title: String) = scrollTo(hasText(title) and hasClickAction())

    private fun field(label: String) = scrollTo(hasText(label) and hasSetTextAction())

    private fun scrollTo(matcher: SemanticsMatcher) = run {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        compose.onNode(matcher)
    }

    private val save
        get() = compose.onNodeWithText("Save backup")

    @Test
    fun `everything but the logins is saved without any effort`() {
        show()
        row("Settings and folders").assertIsOn()
        row("Commands").assertIsOn().assertTextContains("2 templates and 1 shortcut")
        row("Saved links").assertIsOn().assertTextContains("3 links")
        row("List of downloads").assertIsOn().assertTextContains("214 downloads")
        // This has to be true as well as long as they are left out.
        row("Logins").assertIsOff().assertTextContains("With them, whoever opens", substring = true)

        save.performClick()

        assertEquals(listOf("save [Settings, Commands, Links, History] null"), calls)
    }

    @Test
    fun `nothing is saved if nothing was chosen`() {
        show()
        val titles = listOf("Settings and folders", "Commands", "Saved links", "List of downloads")
        for (title in titles) row(title).performClick()

        save.assertIsNotEnabled()
    }

    @Test
    fun `what is not there cannot be saved`() {
        show(BackupState(BackupSummary()))

        row("Settings and folders").assertIsOn()
        for (title in listOf("Commands", "Saved links", "List of downloads", "Logins")) {
            row(title).assertIsOff().assertIsNotEnabled().assertTextContains("Nothing there yet")
        }
        save.performClick()

        assertEquals(listOf("save [Settings] null"), calls)
    }

    @Test
    fun `the archive can be saved without a history`() {
        show(BackupState(BackupSummary(archived = 1200)))

        val row = row("List of downloads")
        row.assertIsOn().assertTextContains("1,200 entries in the download archive")
        save.performClick()

        assertEquals(listOf("save [Settings, History] null"), calls)
    }

    @Test
    fun `logins need a password`() {
        show()

        row("Logins").performClick()

        scrollTo(hasText("Logins require one", substring = true)).assertExists()
        // Nobody can turn it off.
        compose.onNode(hasText("Protect with a password") and hasClickAction()).assertDoesNotExist()
        save.performClick()
        field("Password").assertTextContains("At least 8 characters")
        assertEquals(emptyList<String>(), calls)

        field("Password").performTextInput("correct horse")
        field("Repeat the password").assertTextContains("The passwords do not match")
        save.performClick()
        assertEquals(emptyList<String>(), calls)

        field("Repeat the password").performTextInput("correct horse")
        save.performClick()
        val everything = "[Settings, Commands, Links, History, Logins]"
        assertEquals(listOf("save $everything correct horse"), calls)
    }

    @Test
    fun `everything else can have a password as well`() {
        show(BackupState(full.copy(hasLoginInCommands = true)))
        row("Commands")
            .assertTextContains("2 templates and 1 shortcut. They contain login details.")

        row("Protect with a password").assertIsEnabled().assertIsOff().performClick()
        // Nobody else can read them now.
        row("Commands").assertTextContains("2 templates and 1 shortcut")
        field("Password").performTextInput("correct horse")
        field("Repeat the password").performTextInput("correct horse")
        save.performClick()

        assertEquals(
            listOf("save [Settings, Commands, Links, History] correct horse"),
            calls,
        )
    }

    // Somebody who changes their mind does not want a password that they cannot see any more.
    @Test
    fun `a password that is not needed any more does not count`() {
        show()
        row("Logins").performClick()
        field("Password").performTextInput("correct horse")
        field("Repeat the password").performTextInput("correct horse")

        row("Logins").performClick()
        save.performClick()

        assertEquals(listOf("save [Settings, Commands, Links, History] null"), calls)
    }

    @Test
    fun `the login for a proxy gets into the file only with a password`() {
        settings[Connection.Proxy] = "http://me:secret@proxy.example:8080"
        show()
        val warning = "Without a password, your proxy login is left out"
        row("Settings and folders").assertTextContains(warning)

        row("Protect with a password").performClick()

        row("Settings and folders").assertIsOn()
        compose.onNodeWithText(warning).assertDoesNotExist()
    }

    // The button on the keyboard does the same as the one below.
    @Test
    fun `without anything to save the keyboard does not save either`() {
        show(BackupState(BackupSummary(archived = 1200)))
        for (part in listOf("Settings and folders", "List of downloads")) row(part).performClick()
        row("Protect with a password").performClick()
        field("Password").performTextInput("correct horse")
        field("Repeat the password").performTextInput("correct horse")

        field("Repeat the password").performImeAction()

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `nobody can save twice at the same time`() {
        show(BackupState(full, isSaving = true))

        compose.onNodeWithText("Saving").assertIsNotEnabled()
    }

    @Test
    fun `there is nothing to choose before everything has been counted`() {
        show(BackupState())

        save.assertIsNotEnabled()
        compose.onNodeWithText("Restore").performClick()
        assertEquals(listOf("restore"), calls)
    }

    @Test
    fun `a new password is long enough and typed twice`() {
        assertEquals(PasswordProblem.TooShort, PasswordProblem.of("", ""))
        assertEquals(PasswordProblem.TooShort, PasswordProblem.of("1234567", "1234567"))
        assertEquals(PasswordProblem.Different, PasswordProblem.of("12345678", "1234567"))
        assertEquals(PasswordProblem.Different, PasswordProblem.of("Password", "password"))
        assertNull(PasswordProblem.of("12345678", "12345678"))
    }
}
