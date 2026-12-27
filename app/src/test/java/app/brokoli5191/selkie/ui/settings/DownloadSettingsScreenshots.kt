package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.ArchiveEntry
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test

class DownloadSettingsScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()

    /** @param message appears at the lower edge */
    private fun showDownloads(
        allowed: AllowedByAndroid = AllowedByAndroid(notifications = true, background = false),
        @StringRes message: Int? = null,
    ) = show {
        val snackbars = remember { SnackbarHostState() }
        SelkieTheme(selkieColors(look.isDark)) {
            DownloadSettingsScreen(
                settings = settings,
                allowed = allowed,
                actions = nobody<DownloadSettingsActions>(),
                onAddTile = {},
                snackbars = snackbars,
            )
        }
        if (message != null) {
            val text = stringResource(message)
            LaunchedEffect(snackbars) {
                snackbars.showSnackbar(text, duration = SnackbarDuration.Indefinite)
            }
        }
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    @Test
    fun `as it comes`() {
        showDownloads()
        photograph("settings/downloads")
        scrollTo("Download archive")
        photograph("settings/downloads_end")
    }

    @Test
    fun `much is changed`() {
        settings[Behavior.AskFirst] = false
        settings[Behavior.Incognito] = true
        settings[Behavior.Archive] = true
        settings[Extras.SponsorBlock] = true
        settings[Extras.SponsorCategories] = "all,-preview"
        showDownloads(AllowedByAndroid(notifications = false, background = true))
        photograph("settings/downloads_changed")
        scrollTo("Download archive")
        photograph("settings/downloads_changed_end")
    }

    @Test
    fun `the tile was refused`() {
        showDownloads(message = R.string.tile_not_added)
        // The row of the tile is the next one, and the message leaves enough room for both.
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(2)
        photograph("settings/downloads_tile_refused")
    }

    @Test
    fun `asking what to cut out`() {
        settings[Extras.SponsorBlock] = true
        showDownloads()
        scrollTo("What is cut out")
        compose.onNodeWithText("What is cut out").press()
        photograph("settings/downloads_sponsor_dialog")
    }

    private fun item(line: String, title: String? = null) = ArchiveItem(ArchiveEntry(line), title)

    private val items =
        listOf(
            item("youtube Zk3vQ8sW0aE", "How sea caves are made"),
            item("soundcloud 1407325196", "Lanterns"),
            item("youtube p7RrT2mXc4U"),
            item("vimeo 811460923", "Knitting a fisherman's sweater in ten evenings"),
            item("instagram CxT0wKdM9fL"),
        )

    private fun archive(name: String, state: ArchiveState) =
        photograph("settings/$name") {
            ArchiveScreen(
                state = state,
                onSearch = {},
                onImport = {},
                onRemove = {},
                onRemoveFound = {},
                onBack = {},
                snackbars = SnackbarHostState(),
            )
        }

    @Test
    fun `what was downloaded`() {
        archive("archive", ArchiveState(items, count = items.size))
        compose.onNodeWithContentDescription("Remove all").press()
        photograph("settings/archive_remove_dialog")
    }

    @Test
    fun `searching among it`() =
        archive("archive_search", ArchiveState(items.take(1), count = 50_000, query = "sea"))

    @Test
    fun `finding nothing`() =
        archive("archive_nothing_found", ArchiveState(emptyList(), count = 5, query = "otters"))

    @Test fun `nothing was downloaded`() = archive("archive_empty", ArchiveState(emptyList(), 0))
}
