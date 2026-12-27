package app.brokoli5191.selkie.ui.backup

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.brokoli5191.selkie.backup.BackupContent
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.BackupSamples
import app.brokoli5191.selkie.backup.BackupSummary
import app.brokoli5191.selkie.backup.LooseEnds
import app.brokoli5191.selkie.backup.RestoreMode
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.SdCardProblem
import app.brokoli5191.selkie.ui.settings.writingTo
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import okhttp3.OkHttp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Backups as the page for restoring shows them. */
object RestoreSamples {
    val summary =
        BackupSummary(templates = 2, shortcuts = 1, links = 3, downloads = 214, websites = 2)

    val ready =
        RestoreState.Ready(
            createdAt = BackupSamples.TODAY,
            parts = BackupPart.entries.toSet(),
            summary = summary,
            modes = RestoreMode.entries,
            mode = RestoreMode.Add,
            replacesSomething = true,
        )

    val replacing = ready.copy(mode = RestoreMode.Replace)

    val brokenFolders =
        listOf(
            BrokenFolder(FolderUse.Videos, "Movies/Clips", FolderProblem.NotAllowed),
            BrokenFolder(FolderUse.Images, "Pictures/Saved", FolderProblem.NotAllowed),
        )
}

@RunWith(RobolectricTestRunner::class)
class RestoreScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()
    private var state by mutableStateOf<RestoreState>(RestoreState.Reading)

    private fun show(
        first: RestoreState,
        brokenFolders: List<BrokenFolder> = emptyList(),
        sdCardProblem: SdCardProblem? = null,
    ) {
        state = first
        compose.setContent {
            SelkieTheme {
                RestoreScreen(
                    state,
                    brokenFolders,
                    sdCardProblem,
                    writingTo(calls),
                    SnackbarHostState(),
                )
            }
        }
    }

    private fun scrollTo(matcher: SemanticsMatcher) = run {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        compose.onNode(matcher)
    }

    private fun row(title: String) = scrollTo(hasText(title) and hasClickAction())

    private fun part(title: String) = scrollTo(hasText(title))

    @Test
    fun `a backup with a password has to be opened first`() {
        show(RestoreState.Locked())
        compose.onNodeWithText("Open").assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextInput("correct horsf")
        compose.onNodeWithText("Open").performClick()
        assertEquals(listOf("open correct horsf"), calls)

        state = RestoreState.Locked(isOpening = true)
        compose.onNodeWithText("Opening").assertIsNotEnabled()

        state = RestoreState.Locked(isWrong = true)
        compose.onNodeWithText("This is not the right password").assertExists()
        // It can be corrected.
        compose.onNodeWithText("Open").assertIsEnabled()
    }

    @Test
    fun `adding says what it leaves alone`() {
        show(RestoreSamples.ready)

        compose.onNodeWithText("From December 27, 2026", substring = true).assertExists()
        part("Settings and folders").assertTextContains("Yours stay as they are")
        part("Logins").assertTextContains("Yours stay as they are")
        part("Commands").assertTextContains("2 templates and 1 shortcut")
        part("Download history").assertTextContains("214 downloads, but not their files")

        compose
            .onNode(hasText("Add") and !hasText("What is missing", substring = true))
            .performClick()
        assertEquals(listOf("restore"), calls)
    }

    @Test
    fun `replacing names everything that is in the backup`() {
        show(RestoreSamples.ready)
        row("Replace").performClick()
        assertEquals(listOf("choose Replace"), calls)

        state = RestoreSamples.replacing
        row("What is in the backup takes the place of what you have here.").assertIsSelected()
        part("Logins").assertTextContains("For 2 websites")
    }

    @Test
    fun `nobody is asked for anything on a new phone`() {
        show(
            RestoreSamples.replacing.copy(
                modes = listOf(RestoreMode.Replace),
                replacesSomething = false,
            ),
        )

        compose.onNodeWithText("Replace").assertDoesNotExist()
        compose
            .onNodeWithText("What is in the backup takes the place of what you have here.")
            .assertDoesNotExist()
        compose.onNodeWithText("Restore").performClick()
        assertEquals(listOf("restore"), calls)
    }

    @Test
    fun `without a choice it says that something is replaced`() {
        show(RestoreSamples.replacing.copy(modes = listOf(RestoreMode.Replace)))

        compose
            .onNodeWithText("What is in the backup takes the place of what you have here.")
            .assertExists()
    }

    @Test
    fun `other folders can be chosen for those that do not work`() {
        show(RestoreSamples.replacing, RestoreSamples.brokenFolders, SdCardProblem.NotAllowed)

        row("Video: Movies/Clips").performClick()
        row("SD card").performClick()

        assertEquals(listOf("chooseFolder Videos", "chooseOnSdCard"), calls)

        // Then the folders here stay.
        state = RestoreSamples.ready
        compose.onNodeWithText("Video: Movies/Clips").assertDoesNotExist()
    }

    @Test
    fun `nothing can be changed while it runs`() {
        show(RestoreSamples.ready.copy(isRestoring = true))

        compose.onNodeWithText("Restoring").assertIsNotEnabled()
        row("Replace").assertIsNotEnabled()
    }

    @Test
    fun `says that everything is as before if it has not worked`() {
        show(RestoreSamples.ready.copy(hasFailed = true))

        part("That did not work").assertExists()
        scrollTo(hasText("Everything is as it was before.", substring = true)).assertExists()
    }

    @Test
    fun `every problem with a file is explained`() {
        val titles =
            mapOf(
                BackupContent.Problem.Closed to "The file cannot be opened",
                BackupContent.Problem.NoBackup to "This is not a backup",
                BackupContent.Problem.Damaged to "The backup is damaged",
                BackupContent.Problem.TooNew to "The backup is from a newer Selkie",
            )
        assertEquals(BackupContent.Problem.entries.toSet(), titles.keys)
        show(RestoreState.Reading)
        for ((problem, title) in titles) {
            state = RestoreState.Unusable(problem)
            compose.onNodeWithText(title).assertExists()
        }

        compose.onNodeWithText("Choose another file").performClick()
        assertEquals(listOf("chooseFile"), calls)
    }

    @Test
    fun `leads to what is left to do in the end`() {
        // App Startup does this on a phone.
        OkHttp.initialize(compose.activity)
        val ends = LooseEnds(listOf("https://www.instagram.com/"), proxyLogin = true)
        show(RestoreState.Done(RestoreMode.Replace, ends))

        row("instagram.com").performClick()
        row("Proxy").performClick()
        compose.onNodeWithText("To the downloads").performClick()

        val instagram = "signIn https://www.instagram.com/"
        assertEquals(listOf(instagram, "openNetwork", "finish"), calls)
    }
}
