package app.brokoli5191.selkie.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.brokoli5191.selkie.download.OutputTemplate
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.SdCardProblem
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The window is so high that nothing has to be scrolled. */
@Config(qualifiers = "+h2400dp")
@RunWith(RobolectricTestRunner::class)
class FolderSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private val phone = samplePhone()
    private var state by mutableStateOf(FoldersState(listOf(phone)))
    private var isStorageClosed by mutableStateOf(false)
    private var canAskAgain by mutableStateOf(false)

    /** What the page asked for. */
    private val asked = mutableListOf<String>()
    private val actions =
        object : FolderActions {
            override fun back() = Unit

            override fun choose(use: FolderUse) {
                asked += "$use"
            }

            override fun useUsual(use: FolderUse) {
                asked += "usual $use"
            }

            override fun chooseOnSdCard() {
                asked += "SD card"
            }

            override fun forgetRefused() {
                state = state.copy(refused = null)
            }

            override fun allowAllFiles() {
                asked += "all files"
            }

            override fun allowStorage() {
                asked += "Android"
            }

            override fun openPage(url: String) {
                asked += url
            }
        }

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(settings) {
                FolderSettingsScreen(
                    settings = settings,
                    downloadSettings = sampleDownloadSettings(settings),
                    state = state,
                    isStorageClosed = isStorageClosed,
                    actions = actions,
                    canAskAgain = canAskAgain,
                )
            }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun assertRow(title: String, text: String) {
        compose.waitForIdle()
        compose.onNodeWithText(title).assertTextEquals(title, text)
    }

    // One folder for each type

    @Test
    fun `a tap on a folder asks for another one`() {
        assertRow("Video", "Download/Selkie")
        assertRow("Audio", "Download/Selkie/Audio")
        assertRow("Images", "Pictures/Selkie")

        for (row in listOf("Video", "Audio", "Images")) tap(row)

        assertEquals(listOf("Videos", "Audio", "Images"), asked)
    }

    @Test
    fun `only another folder has a way back`() {
        val wayBack = compose.onNodeWithContentDescription("Use the usual folder again")
        wayBack.assertDoesNotExist()

        settings[Storage.AudioFolder] = File(phone.folder, "Music").path
        assertRow("Audio", "Music")
        wayBack.performClick()

        assertEquals(listOf("usual Audio"), asked)
    }

    @Test
    fun `commands have a folder only if they are on`() {
        compose.onNodeWithText("Commands").assertDoesNotExist()

        settings[Behavior.Commands] = true
        assertRow("Commands", "Download/Selkie")
        tap("Commands")

        assertEquals(listOf("Commands"), asked)
    }

    // Problems

    @Test
    fun `a folder that does not work any more is at the top`() {
        settings[Storage.VideoFolder] = File(phone.folder, "Clips").path
        state = state.copy(problems = mapOf(FolderUse.Videos to FolderProblem.NotAllowed))
        compose.waitForIdle()

        compose.onNodeWithText("Selkie cannot save in Clips").assertIsDisplayed()
        tap("Allow access to all files")

        state = state.copy(problems = mapOf(FolderUse.Videos to FolderProblem.Missing))
        compose.waitForIdle()
        tap("Choose another folder")
        assertEquals(listOf("all files", "Videos"), asked)
    }

    @Test
    fun `folders that nobody uses are no problem`() {
        val problem = mapOf(FolderUse.Commands to FolderProblem.NotAllowed)
        state = state.copy(problems = problem)
        compose.waitForIdle()
        compose.onNodeWithText("Selkie cannot save in Download/Selkie").assertDoesNotExist()

        settings[Behavior.Commands] = true
        compose.waitForIdle()
        compose.onNodeWithText("Selkie cannot save in Download/Selkie").assertIsDisplayed()
    }

    @Test
    fun `a choice that does not work says what can be done`() {
        val refused =
            RefusedFolder(
                FolderUse.Videos,
                File(phone.folder, "Music"),
                FolderProblem.NotAllowed,
            )
        state = state.copy(refused = refused)
        compose.waitForIdle()

        compose.onNodeWithText("Selkie cannot save in Music").assertIsDisplayed()
        tap("Allow access to all files")
        tap("Choose another folder")

        assertEquals(listOf("all files", "Videos"), asked)
        compose.onNodeWithText("Selkie cannot save in Music").assertDoesNotExist()
    }

    @Test
    fun `the permission comes before everything else`() {
        state = state.copy(problems = mapOf(FolderUse.Videos to FolderProblem.NotAllowed))
        isStorageClosed = true
        compose.waitForIdle()

        compose.onNodeWithText("Allow access to all files").assertDoesNotExist()
        tap("Open settings")
        canAskAgain = true
        compose.waitForIdle()
        tap("Allow")

        assertEquals(listOf("Android", "Android"), asked)
    }

    // One folder for everything

    @Test
    fun `phones without a card do not talk about one`() {
        compose.onNodeWithText("Save on the SD card").assertDoesNotExist()

        state = state.copy(volumes = listOf(phone, sampleCard))
        compose.waitForIdle()

        compose.onNodeWithText("Save on the SD card").assertIsOff()
    }

    @Test
    fun `the card needs a folder first`() {
        state = state.copy(volumes = listOf(phone, sampleCard))
        compose.waitForIdle()
        tap("Save on the SD card").assertIsOff()
        assertEquals(listOf("SD card"), asked)

        settings[Storage.SdCardFolder] = SD_CARD_FOLDER
        tap("Save on the SD card").assertIsOn()
        assertTrue(settings[Storage.UseSdCard])
        assertRow("Folder on the card", "SD card/Selkie")
        compose.onNodeWithText("On the SD card").assertIsDisplayed()
        compose.onNodeWithText("Video").assertDoesNotExist()

        tap("Folder on the card")
        assertEquals(listOf("SD card", "SD card"), asked)
        tap("Save on the SD card")
        assertFalse(settings[Storage.UseSdCard])
    }

    @Test
    fun `a missing card is at the top`() {
        settings[Storage.UseSdCard] = true
        settings[Storage.SdCardFolder] = SD_CARD_FOLDER
        state = state.copy(sdCardProblem = SdCardProblem.NotAllowed)
        compose.waitForIdle()

        compose.onNodeWithText("Selkie cannot use the SD card").assertIsDisplayed()
        tap("Choose folder on the card")

        assertEquals(listOf("SD card"), asked)
    }

    @Test
    fun `the hidden folder counts more than the card`() {
        settings[Storage.UseSdCard] = true
        settings[Storage.SdCardFolder] = SD_CARD_FOLDER
        state = state.copy(volumes = listOf(phone, sampleCard))
        tap("Hidden folder").assertIsOn()

        compose.onNodeWithText("In the hidden folder").assertIsDisplayed()
        compose.onNodeWithText("Save on the SD card").assertIsNotEnabled().performClick()
        compose.onNodeWithText("Folder on the card").assertIsNotEnabled().performClick()

        assertTrue(settings[Storage.UseSdCard])
        assertEquals(emptyList<String>(), asked)
    }

    // Subfolders and names

    @Test
    fun `the example changes with the switches`() {
        assertRow("Example", "Download/Selkie")

        tap("For each website")
        assertRow("Example", "Download/Selkie/Youtube")
        tap("For each playlist")
        assertRow("Example", "Download/Selkie/Youtube/My playlist")
        tap("No spaces or special characters")
        assertRow("Example", "Download/Selkie/Youtube/My_playlist")
        tap("Hidden folder")
        assertRow("Example", "Download/.Selkie/Youtube/My_playlist")

        assertTrue(settings[Storage.FolderPerWebsite])
        assertTrue(settings[Storage.FolderPerPlaylist])
        assertTrue(settings[Storage.PlainNames])
        assertTrue(settings[Storage.HiddenFolder])
    }

    @Test
    fun `names show what they look like`() {
        tap("Title + ID")
        assertEquals(OutputTemplate.TITLE_AND_ID, settings[Storage.NameTemplate])
        compose.onNodeWithText("My video [", substring = true).assertIsDisplayed()

        tap("Title")
        assertEquals(OutputTemplate.TITLE, settings[Storage.NameTemplate])
        compose.onNodeWithText("My video.mp4").assertIsDisplayed()
    }

    @Test
    fun `an own template has to work`() {
        tap("Your own")
        val field = compose.onNode(hasSetTextAction())

        field.performTextReplacement("%(id)s.%(ext)s")
        compose.onNodeWithText("The title is missing.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsNotEnabled()

        val template = "%(uploader)s - %(title).160B.%(ext)s"
        field.performTextReplacement("$template ")
        tap("Save")
        assertEquals(template, settings[Storage.NameTemplate])
        assertRow("Your template", template)

        // It is not lost if somebody tries something else.
        tap("Title")
        tap("Your own")
        assertEquals(template, settings[Storage.NameTemplate])
    }

    @Test
    fun `the documentation is one tap away`() {
        tap("Your own")
        tap("Documentation of yt-dlp")

        assertEquals(listOf("https://github.com/yt-dlp/yt-dlp#output-template"), asked)
    }

    private companion object {
        const val SD_CARD_FOLDER =
            "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ASelkie"
    }
}
