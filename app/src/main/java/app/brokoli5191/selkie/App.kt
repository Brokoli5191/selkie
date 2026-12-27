package app.brokoli5191.selkie

import android.annotation.SuppressLint
import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.core.content.getSystemService
import androidx.core.content.pm.PackageInfoCompat
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.engine.EngineSetup
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.ui.page.settings.directory.Directory
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.util.AUDIO_DIRECTORY
import app.brokoli5191.selkie.util.COMMAND_DIRECTORY
import app.brokoli5191.selkie.util.FileUtil
import app.brokoli5191.selkie.util.PreferenceUtil
import app.brokoli5191.selkie.util.PreferenceUtil.getString
import app.brokoli5191.selkie.util.PreferenceUtil.updateString
import app.brokoli5191.selkie.util.SDCARD_URI
import app.brokoli5191.selkie.util.VIDEO_DIRECTORY
import com.google.android.material.color.DynamicColors
import com.tencent.mmkv.MMKV
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform

class App : Application() {
    @Volatile private var isReady = false

    override fun onCreate() {
        super.onCreate()
        val androidHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            // The report needs what onCreate prepares. Without it, Android has to tell the user.
            val isReported = isReady && runCatching { startCrashReportActivity(e) }.isSuccess
            if (!isReported) androidHandler?.uncaughtException(thread, e)
        }
        MMKV.initialize(this)
        context = applicationContext
        packageInfo =
            if (Build.VERSION.SDK_INT >= 33) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                packageManager.getPackageInfo(packageName, 0)
            }
        applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        clipboard = getSystemService()!!
        connectivityManager = getSystemService()!!

        val downloads =
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        videoDownloadDir = VIDEO_DIRECTORY.getString(File(downloads, "Selkie").path)
        audioDownloadDir = AUDIO_DIRECTORY.getString(File(videoDownloadDir, "Audio").absolutePath)
        if (!PreferenceUtil.containsKey(COMMAND_DIRECTORY)) {
            COMMAND_DIRECTORY.updateString(videoDownloadDir)
        }

        val koin = startKoin { modules(appModule(this@App, applicationScope)) }.koin
        DynamicColors.applyToActivitiesIfAvailable(this)
        koin.get<DownloadNotifications>().createChannels()
        koin.get<QueueObserver>().start(applicationScope)
        applicationScope.launch(Dispatchers.IO) { prepare(koin) }
        isReady = true
    }

    /** Work that takes a moment and that no screen has to wait for. */
    private suspend fun prepare(koin: Koin) {
        val taskIds = { koin.get<Downloader>().tasks.value.mapTo(mutableSetOf(), Task::id) }
        attempt("delete old logs") { koin.get<TaskLogs>().deleteAllBut(taskIds) }
        attempt("delete old parts") { koin.get<MediaLibrary>().deleteStagingAllBut(taskIds) }
        attempt("delete old cookies") { koin.get<CookieStore>().deleteOldCopies() }
        attempt("export the cookies") { koin.get<CookieStore>().export() }
        attempt("delete an old APK") { AppUpdates.deleteOutdatedApk(this) }
        // If this fails, the first download tries again and tells the user.
        attempt("unpack the programs") { koin.get<EngineSetup>().ensureReady() }
    }

    /** A phone without any free space, for example, is no reason not to start. */
    private suspend fun attempt(what: String, block: suspend () -> Unit) {
        runCatching { block() }.onFailure { Log.w("App", "Could not $what", it) }
    }

    private fun startCrashReportActivity(th: Throwable) {
        th.printStackTrace()
        startActivity(
            Intent(this, CrashReportActivity::class.java)
                .setAction("$packageName.error_report")
                .apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    putExtra("error_report", getVersionReport() + "\n" + th.stackTraceToString())
                },
        )
    }

    companion object {
        lateinit var clipboard: ClipboardManager
        lateinit var videoDownloadDir: String
        lateinit var audioDownloadDir: String
        lateinit var applicationScope: CoroutineScope
        lateinit var connectivityManager: ConnectivityManager
        lateinit var packageInfo: PackageInfo

        /** Saves the folder and returns how to show it, or null if files cannot go there. */
        fun updateDownloadDir(uri: Uri, directoryType: Directory): String? {
            if (directoryType == Directory.SDCARD) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                SDCARD_URI.updateString(uri.toString())
                return uri.toString()
            }
            val path = FileUtil.getRealPath(uri) ?: return null
            when (directoryType) {
                Directory.AUDIO -> {
                    audioDownloadDir = path
                    AUDIO_DIRECTORY.updateString(path)
                }

                Directory.VIDEO -> {
                    videoDownloadDir = path
                    VIDEO_DIRECTORY.updateString(path)
                }

                Directory.CUSTOM_COMMAND -> COMMAND_DIRECTORY.updateString(path)
                Directory.SDCARD -> Unit
            }
            return path
        }

        fun getVersionReport(): String {
            val versionName = packageInfo.versionName
            val versionCode = PackageInfoCompat.getLongVersionCode(packageInfo)
            val release =
                if (Build.VERSION.SDK_INT >= 30) {
                    Build.VERSION.RELEASE_OR_CODENAME
                } else {
                    Build.VERSION.RELEASE
                }
            return StringBuilder()
                .append("App version: $versionName ($versionCode)\n")
                .append("Device information: Android $release (API ${Build.VERSION.SDK_INT})\n")
                .append("Supported ABIs: ${Build.SUPPORTED_ABIS.contentToString()}\n")
                .append(
                    "yt-dlp version: ${KoinPlatform.getKoin().get<InstalledYtDlp>().version.value}\n",
                )
                .toString()
        }

        fun isDebugBuild(): Boolean = BuildConfig.DEBUG

        @SuppressLint("StaticFieldLeak") lateinit var context: Context
    }
}
