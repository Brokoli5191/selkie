package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.update.AppUpdates.Apk
import app.brokoli5191.selkie.update.AppVersion
import app.brokoli5191.selkie.update.AvailableUpdate
import app.brokoli5191.selkie.update.GitHubRelease
import app.brokoli5191.selkie.update.ReleaseAsset
import app.brokoli5191.selkie.update.UpdateProblem
import org.junit.Test

class UpdatesScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()

    /** The noon of 12 December 2026. */
    private val lastCheck = 1_797_076_800_000

    private fun updates(
        name: String,
        app: AppStatus = AppStatus.Current,
        ytDlp: YtDlpStatus = YtDlpStatus.NotChecked(lastCheck),
        version: String = "2026.12.12",
        canInstall: Boolean = true,
        isDownloading: Boolean = false,
    ) =
        photograph("settings/$name") {
            UpdatesScreen(
                app = AppUpdateState("1.0.0", app, isDownloading),
                ytDlp = YtDlpUpdateState(version, ytDlp),
                settings = settings,
                canInstall = canInstall,
                actions = nobody<UpdatesActions>(),
                snackbars = SnackbarHostState(),
            )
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
    fun `nobody has looked yet`() =
        updates(
            name = "updates",
            app = AppStatus.NotChecked(lastCheck = 0),
            ytDlp = YtDlpStatus.NotChecked(lastCheck = 0),
            version = "",
        )

    @Test
    fun looking() =
        updates("updates_looking", app = AppStatus.Checking, ytDlp = YtDlpStatus.Checking)

    @Test
    fun `everything is current`() {
        updates("updates_current", ytDlp = YtDlpStatus.Current)
        scrollTo("Update by itself")
        compose.onNodeWithText("Update by itself").press()
        photograph("settings/updates_interval_dialog")
    }

    @Test
    fun `without a connection`() =
        updates(
            name = "updates_offline",
            app = AppStatus.CheckFailed(UpdateProblem.Offline),
            ytDlp = YtDlpStatus.Failed(UpdateProblem.Offline),
        )

    @Test
    fun `GitHub refuses`() =
        updates(
            name = "updates_refused",
            app = AppStatus.CheckFailed(UpdateProblem.Refused),
            ytDlp = YtDlpStatus.Failed(UpdateProblem.DoesNotStart),
        )

    @Test
    fun `there is a new version`() {
        updates("updates_new", outdated(Apk.Missing), YtDlpStatus.Updated)
        scrollTo("Update by itself")
        photograph("settings/updates_new_end")
    }

    @Test
    fun `it is downloaded`() =
        updates("updates_loading", outdated(Apk.Loading(percent = 42)), YtDlpStatus.Updating)

    @Test
    fun `it was not downloaded`() =
        updates("updates_not_downloaded", outdated(Apk.Failed(UpdateProblem.PhoneFull)))

    @Test
    fun `it can be installed`() =
        updates("updates_ready", outdated(Apk.Ready), isDownloading = true)

    @Test
    fun `it may not be installed yet`() =
        updates("updates_not_allowed", outdated(Apk.Ready), canInstall = false)

    @Test
    fun `yt-dlp gets a new version`() = updates("updates_yt_dlp", ytDlp = YtDlpStatus.Updating)

    @Test
    fun `yt-dlp has to wait`() = updates("updates_yt_dlp_waiting", ytDlp = YtDlpStatus.Waiting)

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
