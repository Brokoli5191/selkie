package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import app.brokoli5191.selkie.update.AppUpdates.Apk
import app.brokoli5191.selkie.update.AppVersion
import app.brokoli5191.selkie.update.AvailableUpdate
import app.brokoli5191.selkie.update.GitHubRelease
import app.brokoli5191.selkie.update.ReleaseAsset
import app.brokoli5191.selkie.update.UpdateProblem
import org.junit.Test

class UpdatesScreenshots(look: Look) : ScreenshotTest(look) {
    // The default depends on the version that is being built.
    private val settings = fakeSettings().apply { this[Updates.AppPreReleases] = false }

    /** The noon of 12 December 2026. */
    private val lastCheck = 1_797_076_800_000

    private fun show(
        app: AppStatus = AppStatus.Current,
        ytDlp: ToolStatus = ToolStatus.NotChecked(lastCheck),
        version: String? = "2026.12.12",
        galleryDl: ToolState = ToolState("1.32.23", ToolStatus.NotChecked(lastCheck)),
        canInstall: Boolean = true,
        isDownloading: Boolean = false,
    ) = show {
        SelkieTheme(selkieColors(look.isDark)) {
            UpdatesScreen(
                app = AppUpdateState("1.0.0", app, isDownloading),
                ytDlp = ToolState(version, ytDlp),
                galleryDl = galleryDl,
                settings = settings,
                canInstall = canInstall,
                actions = nobody<UpdatesActions>(),
                snackbars = SnackbarHostState(),
            )
        }
    }

    private fun outdated(apk: Apk) =
        AppStatus.Outdated(
            AvailableUpdate(
                version = AppVersion(1, 1, 0),
                release = GitHubRelease(tagName = "v1.1.0", body = NOTES),
                asset =
                    ReleaseAsset(
                        name = "Selkie-1.1.0-arm64-v8a.apk",
                        size = 61_400_000,
                        downloadUrl = "https://example.com/selkie.apk",
                    ),
            ),
            apk,
        )

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    @Test
    fun `nobody has looked yet`() {
        show(
            app = AppStatus.NotChecked(lastCheck = 0),
            ytDlp = ToolStatus.NotChecked(lastCheck = 0),
            version = null,
            galleryDl = ToolState(null, ToolStatus.NotChecked(lastCheck = 0)),
        )
        photograph("settings/updates")
    }

    @Test
    fun looking() {
        show(AppStatus.Checking, ToolStatus.Checking)
        photograph("settings/updates_looking")
    }

    @Test
    fun `everything is current`() {
        show(ytDlp = ToolStatus.Current)
        photograph("settings/updates_current")
        scrollTo("Update automatically")
        compose.onNodeWithText("Update automatically").press()
        photograph("settings/updates_interval_dialog")
    }

    @Test
    fun `without a connection`() {
        show(
            app = AppStatus.CheckFailed(UpdateProblem.Offline),
            ytDlp = ToolStatus.Failed(UpdateProblem.Offline),
        )
        photograph("settings/updates_offline")
    }

    @Test
    fun `GitHub refuses`() {
        show(
            app = AppStatus.CheckFailed(UpdateProblem.Refused),
            ytDlp = ToolStatus.Failed(UpdateProblem.DoesNotStart("No")),
        )
        photograph("settings/updates_refused")
    }

    @Test
    fun `there is a new version`() {
        show(outdated(Apk.Missing), ToolStatus.Updated)
        photograph("settings/updates_new")
        scrollTo("Update after an error")
        photograph("settings/updates_new_end")
    }

    @Test
    fun `it is downloaded`() {
        show(outdated(Apk.Loading(percent = 42)), ToolStatus.Updating)
        photograph("settings/updates_loading")
    }

    @Test
    fun `it was not downloaded`() {
        show(outdated(Apk.Failed(UpdateProblem.PhoneFull)))
        photograph("settings/updates_not_downloaded")
    }

    @Test
    fun `it can be installed`() {
        show(outdated(Apk.Ready), isDownloading = true)
        photograph("settings/updates_ready")
    }

    @Test
    fun `it may not be installed yet`() {
        show(outdated(Apk.Ready), canInstall = false)
        photograph("settings/updates_not_allowed")
    }

    @Test
    fun `yt-dlp gets a new version`() {
        show(ytDlp = ToolStatus.Updating)
        photograph("settings/updates_yt_dlp")
    }

    @Test
    fun `yt-dlp has to wait`() {
        show(ytDlp = ToolStatus.Waiting)
        photograph("settings/updates_yt_dlp_waiting")
    }

    private fun galleryDl(name: String, version: String?, status: ToolStatus) {
        show(galleryDl = ToolState(version, status))
        scrollTo("Update after an error")
        photograph("settings/$name")
    }

    @Test
    fun `gallery-dl is not there`() =
        galleryDl("updates_gallery_dl_missing", null, ToolStatus.NotChecked(0))

    @Test
    fun `gallery-dl is on its way`() =
        galleryDl("updates_gallery_dl_installing", null, ToolStatus.Checking)

    @Test
    fun `gallery-dl does not start`() =
        galleryDl(
            "updates_gallery_dl_does_not_start",
            null,
            ToolStatus.Failed(UpdateProblem.DoesNotStart("No")),
        )

    @Test
    fun `gallery-dl is there`() = galleryDl("updates_gallery_dl", "1.32.23", ToolStatus.Current)

    private companion object {
        val NOTES =
            """
            ### New
            - **Folders for each playlist**, if you want them
            - The list of formats shows which ones your phone can play

            ### Fixed
            - Links from `m.youtube.com` were not recognized ([#12](https://example.com/12))

            ---
            ### Which file do I need?
            Most phones need `arm64-v8a`.
            """
                .trimIndent()
    }
}
