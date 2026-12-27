package app.brokoli5191.selkie.update

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.util.ProjectLinks
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

/** Keeps the installed app up to date with Selkie's own GitHub releases. */
class AppUpdates(
    private val context: Context,
    private val settings: Settings,
    private val client: ReleaseClient = ReleaseClient(RELEASES_URL),
    private val installed: AppVersion? = AppVersion.parse(BuildConfig.VERSION_NAME),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutableAvailable = MutableStateFlow<AvailableUpdate?>(null)

    /** What the last check has found. */
    val available: StateFlow<AvailableUpdate?> = mutableAvailable.asStateFlow()

    /** Returns null when the app is up to date or nothing has been released yet. */
    suspend fun check(): AvailableUpdate? {
        val update = installed?.let {
            ReleaseSelector.select(
                releases = client.releases(),
                installed = it,
                includePreReleases = settings[Updates.AppPreReleases],
                supportedAbis = Build.SUPPORTED_ABIS.asList(),
            )
        }
        settings[Memory.AppCheck] = now()
        mutableAvailable.value = update
        return update
    }

    /** Checks once a day if the user wants that. If it fails, nobody needs to know. */
    suspend fun checkIfDue() {
        val due = settings[Memory.AppCheck] + 1.days.inWholeMilliseconds
        if (!settings[Updates.App] || now() < due) return
        try {
            check()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AppUpdates", "Could not look for a new version", e)
        }
    }

    fun download(update: AvailableUpdate): Flow<ApkDownload> =
        if (versionOf(apk) == update.version) flowOf(ApkDownload.Finished(apk))
        else client.download(update.asset, apk)

    /** Hands the downloaded APK to the system's installer. */
    fun install() {
        val uri = FileProvider.getUriForFile(context, SavedFiles.authority(context), apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    /** Removes the downloaded APK once it is installed or of no use any more. */
    fun deleteOutdatedApk() {
        if (!apk.exists()) return
        val downloaded = versionOf(apk)
        if (downloaded == null || installed == null || downloaded <= installed) apk.delete()
    }

    private val apk: File
        get() = File(context.getExternalFilesDir("apk"), "latest.apk")

    private fun versionOf(apk: File): AppVersion? =
        AppVersion.parse(
            context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)?.versionName,
        )

    private companion object {
        const val RELEASES_URL =
            "https://api.github.com/repos/${ProjectLinks.OWNER}/${ProjectLinks.NAME}/releases"
    }
}
