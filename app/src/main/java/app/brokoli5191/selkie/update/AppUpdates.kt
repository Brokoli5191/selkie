package app.brokoli5191.selkie.update

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.util.FileUtil.getFileProvider
import app.brokoli5191.selkie.util.PRE_RELEASE
import app.brokoli5191.selkie.util.PreferenceUtil.getInt
import app.brokoli5191.selkie.util.ProjectLinks
import app.brokoli5191.selkie.util.UPDATE_CHANNEL
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Keeps the installed app up to date with Selkie's own GitHub releases. */
object AppUpdates {

    private const val RELEASES_URL =
        "https://api.github.com/repos/${ProjectLinks.OWNER}/${ProjectLinks.NAME}/releases"

    private val client = ReleaseClient(RELEASES_URL)

    val installedVersion: AppVersion? = AppVersion.parse(BuildConfig.VERSION_NAME)

    /** Returns null when the app is up to date or nothing has been released yet. */
    suspend fun check(): AvailableUpdate? {
        val installed = installedVersion ?: return null
        return ReleaseSelector.select(
            releases = client.releases(),
            installed = installed,
            includePreReleases = UPDATE_CHANNEL.getInt() == PRE_RELEASE,
            supportedAbis = Build.SUPPORTED_ABIS.asList(),
        )
    }

    fun download(context: Context, update: AvailableUpdate): Flow<ApkDownload> {
        val apk = apkFile(context)
        return if (versionOf(context, apk) == update.version) flowOf(ApkDownload.Finished(apk))
        else client.download(update.asset, apk)
    }

    /** Hands the downloaded APK to the system's installer. */
    fun install(context: Context) {
        val uri = FileProvider.getUriForFile(context, context.getFileProvider(), apkFile(context))
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    /** Removes the downloaded APK once it is installed or of no use any more. */
    fun deleteOutdatedApk(context: Context) {
        val apk = apkFile(context)
        if (!apk.exists()) return
        val downloaded = versionOf(context, apk)
        val installed = installedVersion
        if (downloaded == null || installed == null || downloaded <= installed) apk.delete()
    }

    private fun apkFile(context: Context) = File(context.getExternalFilesDir("apk"), "latest.apk")

    private fun versionOf(context: Context, apk: File): AppVersion? =
        AppVersion.parse(
            context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)?.versionName,
        )
}
