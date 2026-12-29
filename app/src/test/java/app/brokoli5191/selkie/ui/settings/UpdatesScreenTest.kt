package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.settings.UpdateInterval
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.update.AppStatus
import app.brokoli5191.selkie.ui.update.current
import app.brokoli5191.selkie.ui.update.outdated
import app.brokoli5191.selkie.update.AppUpdates.Apk
import app.brokoli5191.selkie.update.AppVersion
import app.brokoli5191.selkie.update.UpdateProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdatesScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private val calls = mutableListOf<String>()
    private var app by mutableStateOf(current)
    private var ytDlp by mutableStateOf(ToolState("2026.12.12", ToolStatus.Current))
    private var galleryDl by mutableStateOf(ToolState(null, ToolStatus.NotChecked(0)))
    private var canInstall by mutableStateOf(true)

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(settings) {
                UpdatesScreen(
                    app = app,
                    ytDlp = ytDlp,
                    galleryDl = galleryDl,
                    settings = settings,
                    canInstall = canInstall,
                    actions = writingTo(calls),
                    snackbars = SnackbarHostState(),
                )
            }
        }
    }

    private fun row(text: String) =
        compose
            .onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText(text, substring = true))
            .let { compose.onNodeWithText(text, substring = true) }

    @Test
    fun `somebody can look for a new Selkie`() {
        row("Check for updates").performClick()

        app = current.copy(status = AppStatus.Checking)
        compose.waitForIdle()
        compose.onNodeWithText("Check for updates").assertDoesNotExist()

        app = current.copy(status = AppStatus.CheckFailed(UpdateProblem.Offline))
        compose.waitForIdle()
        row("Version 1.0.0").assertExists()
        row("Check for updates").performClick()

        assertEquals(listOf("lookForApp", "lookForApp"), calls)
    }

    @Test
    fun `looking again and again only changes the line below the headline`() {
        repeat(3) {
            app = current.copy(status = AppStatus.Checking)
            compose.waitForIdle()
            row("Selkie is up to date").assertExists()
            row("Checking for updates").assertExists()
            compose.onNodeWithText("Version 1.0.0").assertDoesNotExist()

            app = current
            compose.waitForIdle()
            row("Selkie is up to date").assertExists()
            row("Version 1.0.0").assertExists()
        }
    }

    @Test
    fun `trying again and again without a connection does not touch the headline either`() {
        repeat(3) {
            app = current.copy(status = AppStatus.CheckFailed(UpdateProblem.Offline))
            ytDlp = ytDlp.copy(status = ToolStatus.Failed(UpdateProblem.Offline))
            compose.waitForIdle()
            row("Could not check for updates").assertExists()
            row("The update failed").assertExists()

            app = current.copy(status = AppStatus.Checking)
            ytDlp = ytDlp.copy(status = ToolStatus.Checking)
            compose.waitForIdle()
            row("Could not check for updates")
                .assertTextContains("Checking for updates\nVersion 1.0.0")
            row("The update failed").assertTextContains("Checking for updates\nVersion 2026.12.12")
        }
    }

    @Test
    fun `a new Selkie is downloaded, stopped and repeated`() {
        app = outdated(notes = "- Folders\n---\nFiles")
        compose.waitForIdle()
        row("Folders").assertExists()
        compose.onNodeWithText("Files", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Download").performClick()

        app = outdated(Apk.Loading(42))
        compose.waitForIdle()
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cancel").performClick()

        app = outdated(Apk.Failed(UpdateProblem.Damaged))
        compose.waitForIdle()
        compose.onNodeWithText("Download").performClick()

        assertEquals(listOf("downloadApp", "cancelDownload", "downloadApp"), calls)
    }

    @Test
    fun `a new Selkie can be skipped, and looking for updates brings it back`() {
        app = outdated()
        compose.waitForIdle()
        compose.onNodeWithText("Check for updates").assertDoesNotExist()
        compose.onNodeWithText("Skip").performClick()

        app = current.copy(status = AppStatus.Skipped(AppVersion(1, 1, 0)))
        compose.waitForIdle()
        compose.onNodeWithText("Skip").assertDoesNotExist()
        row("Version 1.1.0 skipped").assertExists()
        row("Check for updates").performClick()

        assertEquals(listOf("skipApp", "lookForApp"), calls)
    }

    @Test
    fun `installing needs the permission of Android`() {
        app = outdated(Apk.Ready)
        canInstall = false
        compose.waitForIdle()
        compose.onNodeWithText("Install").assertDoesNotExist()
        row("Open settings").performClick()

        canInstall = true
        compose.waitForIdle()
        compose.onNodeWithText("Open settings").assertDoesNotExist()
        compose.onNodeWithText("Install").performClick()

        assertEquals(listOf("allowInstalling", "installApp"), calls)
    }

    @Test
    fun `it is a choice when and what Selkie looks for`() {
        row("Check automatically").assertIsOn().performClick()
        assertFalse(settings[Updates.App])

        settings[Updates.AppPreReleases] = false
        compose.waitForIdle()
        row("Test versions").performClick()
        assertEquals(listOf("offerPreReleases true"), calls)
    }

    @Test
    fun `yt-dlp can be updated unless that is happening already`() {
        row("Update now").performClick()

        for (status in listOf(ToolStatus.Checking, ToolStatus.Updating, ToolStatus.Waiting)) {
            ytDlp = ytDlp.copy(status = status)
            compose.waitForIdle()
            row("Versions")
            compose.onNodeWithText("Update now").assertDoesNotExist()
        }

        ytDlp = ytDlp.copy(status = ToolStatus.Failed(UpdateProblem.DoesNotStart("No")))
        compose.waitForIdle()
        row("Version 2026.12.12").assertExists()
        row("Update now").performClick()
        row("Stable").performClick()
        assertEquals(listOf("update YtDlp", "update YtDlp", "choose Stable"), calls)
    }

    @Test
    fun `no version is named as long as yt-dlp is not unpacked`() {
        ytDlp = ToolState(null, ToolStatus.NotChecked(0))
        compose.waitForIdle()
        row("yt-dlp is not set up yet").assertExists()
        compose.onNodeWithText("Not checked yet", substring = true).assertDoesNotExist()

        ytDlp = ToolState(null, ToolStatus.Failed(UpdateProblem.PhoneFull))
        compose.waitForIdle()
        row("There is not enough free space on your phone.")
            .assertTextEquals(
                "The update failed",
                "There is not enough free space on your phone.",
            )
    }

    @Test
    fun `gallery-dl is installed when somebody wants it`() {
        row("Images need gallery-dl").assertExists()
        compose.onNodeWithText("Remove gallery-dl").assertDoesNotExist()
        row("Install").performClick()

        galleryDl = ToolState(null, ToolStatus.Checking)
        compose.waitForIdle()
        row("Installing gallery-dl").assertExists()
        compose.onNodeWithText("Install").assertDoesNotExist()

        val message = "gallery-dl 1.32.23 does not start on this device (exit code 159)"
        galleryDl = ToolState(null, ToolStatus.Failed(UpdateProblem.DoesNotStart(message)))
        compose.waitForIdle()
        row("gallery-dl does not run on this phone").assertExists()
        row("Details").performClick()
        compose.onNodeWithText(message).assertExists()
        compose.onNodeWithText("Close").performClick()
        row("Install").performClick()

        assertEquals(listOf("update GalleryDl", "update GalleryDl"), calls)
    }

    // Videos and audio do not work either then, as the text would promise.
    @Test
    fun `gallery-dl is not to blame if nothing starts`() {
        val texts =
            mapOf(
                ErrorCategory.PythonDoesNotStart to
                    "When you try again, Selkie sets itself up anew. That takes a moment.",
                ErrorCategory.PythonStillDoesNotStart to
                    "Download Selkie once more and install it over this one. If you do not " +
                        "delete it first, everything stays as it is.",
            )
        for ((category, text) in texts) {
            val problem = UpdateProblem.DoesNotStart("No", category)
            ytDlp = ytDlp.copy(status = ToolStatus.Failed(problem))
            galleryDl = ToolState(null, ToolStatus.Failed(problem))
            compose.waitForIdle()

            row("A part of Selkie").assertTextContains(text, substring = true)
            row("The update failed").assertTextContains(text, substring = true)
            compose.onNodeWithText("Videos and audio still work.").assertDoesNotExist()
        }
    }

    @Test
    fun `gallery-dl can be updated and removed`() {
        ytDlp = ytDlp.copy(status = ToolStatus.Checking)
        galleryDl = ToolState("1.32.23", ToolStatus.NotChecked(0))
        compose.waitForIdle()
        row("Update now").performClick()
        row("Remove gallery-dl").performClick()

        galleryDl = galleryDl.copy(status = ToolStatus.Checking)
        compose.waitForIdle()
        row("Remove gallery-dl").assertIsNotEnabled()

        assertEquals(listOf("update GalleryDl", "removeGalleryDl"), calls)
    }

    @Test
    fun `both programs are updated as often as somebody wants`() {
        row("Update automatically").performClick()
        compose.onNodeWithText("Every month").performClick()
        compose.waitForIdle()
        assertEquals(UpdateInterval.Month, settings.toolInterval)

        row("Update automatically").performClick()
        compose.onNodeWithText("Off").performClick()
        compose.waitForIdle()
        assertEquals(null, settings.toolInterval)
    }
}
