package app.brokoli5191.selkie.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.SdCardProblem
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import java.io.File
import org.junit.Test

class FolderSettingsScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()
    private val phone = samplePhone()
    private var state by mutableStateOf(FoldersState(listOf(phone)))

    private fun showPage() {
        val downloadSettings = sampleDownloadSettings(settings)
        show {
            SelkieTheme(selkieColors(look.isDark)) {
                FolderSettingsScreen(
                    settings = settings,
                    downloadSettings = downloadSettings,
                    state = state,
                    isStorageClosed = false,
                    actions = nobody<FolderActions>(),
                )
            }
        }
    }

    private fun onPhone(path: String) = File(phone.folder, path)

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    @Test
    fun `as it comes`() {
        showPage()
        photograph("settings/folders")
        scrollTo("No spaces or special characters")
        photograph("settings/folders_end")
    }

    @Test
    fun `much is changed`() {
        settings[Storage.VideoFolder] = onPhone("Movies/From the web").path
        settings[Storage.AudioFolder] = File(sampleCard.folder, "Music/Selkie").path
        settings[Behavior.Commands] = true
        settings[Storage.FolderPerWebsite] = true
        settings[Storage.FolderPerPlaylist] = true
        settings[Storage.PlainNames] = true
        settings[Storage.NameTemplate] = "%(uploader)s/%(title).160B.%(ext)s"
        state = state.copy(volumes = listOf(phone, sampleCard))
        showPage()
        photograph("settings/folders_changed")
        scrollTo("No spaces or special characters")
        photograph("settings/folders_changed_end")
    }

    @Test
    fun `everything is hidden`() {
        settings[Storage.HiddenFolder] = true
        state = state.copy(volumes = listOf(phone, sampleCard))
        showPage()
        photograph("settings/folders_hidden")
    }

    @Test
    fun `a folder that cannot be used any more`() {
        settings[Storage.VideoFolder] = onPhone("Videos of mine").path
        state = state.copy(problems = mapOf(FolderUse.Videos to FolderProblem.NotAllowed))
        showPage()
        photograph("settings/folders_problem")
    }

    @Test
    fun `the card is missing`() {
        settings[Storage.UseSdCard] = true
        settings[Storage.SdCardFolder] =
            "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ASelkie"
        state = state.copy(sdCardProblem = SdCardProblem.Missing)
        showPage()
        photograph("settings/folders_sd_card_problem")
    }

    @Test
    fun `a choice that does not work`() {
        val refused =
            RefusedFolder(FolderUse.Videos, onPhone("Music/Clips"), FolderProblem.NotAllowed)
        state = state.copy(refused = refused)
        showPage()
        photograph("settings/folders_refused_dialog")
    }

    @Test
    fun `asking for a template`() {
        showPage()
        scrollTo("File names")
        compose.onNodeWithText("Your own").clickForPicture()
        photograph("settings/folders_template_dialog")
    }
}
