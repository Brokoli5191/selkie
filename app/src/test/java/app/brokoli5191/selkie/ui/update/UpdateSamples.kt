package app.brokoli5191.selkie.ui.update

import app.brokoli5191.selkie.update.AppUpdates.Apk
import app.brokoli5191.selkie.update.AppVersion
import app.brokoli5191.selkie.update.AvailableUpdate
import app.brokoli5191.selkie.update.GitHubRelease
import app.brokoli5191.selkie.update.ReleaseAsset

/** Nothing new for the installed version 1.0.0. */
val current = AppUpdateState("1.0.0", AppStatus.Current)

/** Version 1.1.0 for somebody who has 1.0.0. */
fun outdated(apk: Apk = Apk.Missing, notes: String? = null, isDownloading: Boolean = false) =
    AppUpdateState(
        version = "1.0.0",
        status =
            AppStatus.Outdated(
                AvailableUpdate(
                    version = AppVersion(1, 1, 0),
                    release = GitHubRelease(tagName = "v1.1.0", body = notes),
                    asset =
                        ReleaseAsset(
                            name = "Selkie-1.1.0-arm64-v8a.apk",
                            size = 61_400_000,
                            downloadUrl = "https://example.com/selkie.apk",
                        ),
                ),
                apk,
            ),
        isDownloading = isDownloading,
    )
