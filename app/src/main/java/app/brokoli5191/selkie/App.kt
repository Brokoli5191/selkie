package app.brokoli5191.selkie

import android.app.Application
import android.content.res.Configuration
import android.util.Log
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.crash.isForCrashReport
import app.brokoli5191.selkie.crash.isProcess
import app.brokoli5191.selkie.crash.reportCrashes
import app.brokoli5191.selkie.download.CommandRunner
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskStore
import app.brokoli5191.selkie.engine.EngineSetup
import app.brokoli5191.selkie.engine.PythonYtDlp
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.InterruptionService
import app.brokoli5191.selkie.service.InterruptionWatch
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.forgetOtherPhone
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.ui.component.addDownloadPictures
import app.brokoli5191.selkie.update.AppUpdates
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.google.android.material.color.DynamicColors
import com.tencent.mmkv.MMKV
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

class App : Application(), SingletonImageLoader.Factory {
    /** For work that goes on whatever is on the screen. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var reports: Reports? = null

    override fun onCreate() {
        super.onCreate()
        if (isForCrashReport() || isProcess(InterruptionService.PROCESS)) return
        reportCrashes { e -> reports?.about(e) }
        MMKV.initialize(this)
        val koin = startKoin { modules(appModule(this@App, scope)) }.koin
        DynamicColors.applyToActivitiesIfAvailable(this)
        koin.get<DownloadNotifications>().createChannels()
        koin.get<QueueObserver>().start(scope)
        koin.get<InterruptionWatch>().start(scope)
        scope.launch(Dispatchers.IO) { prepare(koin) }
        reports = koin.get()
    }

    /** The phone has another language now, or Android's page for this app has chosen one. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The process for crash reports has nothing to put together.
        GlobalContext.getOrNull()?.get<DownloadNotifications>()?.createChannels()
    }

    /** For all pictures on the screen. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context).components { addDownloadPictures() }.crossfade(true).build()

    /** Work that takes a moment and that no screen has to wait for. */
    internal suspend fun prepare(koin: Koin) {
        val downloader = koin.get<Downloader>()
        // Until then, the files of all downloads would look as if they were left over.
        downloader.awaitTasks()
        val tasks = { downloader.tasks.value }
        val taskIds = { tasks().mapTo(mutableSetOf(), Task::id) }
        val activeIds = { tasks().filter { it.state.isActive }.mapTo(mutableSetOf(), Task::id) }
        attempt("notice a new phone") {
            koin.get<Settings>().forgetOtherPhone(File(noBackupFilesDir, "this-phone"))
        }
        attempt("delete old answers") { koin.get<MediaLookup>().deleteOld() }
        if (!koin.get<TaskStore>().hasLostTasks) {
            attempt("delete old logs") { koin.get<TaskLogs>().deleteAllBut(taskIds) }
            attempt("delete old parts") { koin.get<MediaLibrary>().deleteStagingAllBut(taskIds) }
        }
        attempt("delete old cookies") { koin.get<CookieStore>().deleteOldCopies() }
        attempt("delete old commands") { koin.get<CommandRunner>().deleteLeftovers(activeIds) }
        attempt("delete an old gallery-dl") { koin.get<InstalledGalleryDl>().deleteLeftovers() }
        attempt("export the cookies") { koin.get<CookieStore>().export() }
        attempt("delete an old APK") { koin.get<AppUpdates>().deleteOutdatedApk() }
        // If this fails, the first download tries again and tells the user.
        attempt("unpack the programs") {
            koin.get<EngineSetup>().ensureReady()
            koin.get<PythonYtDlp>().compile()
        }
    }

    /** A phone without any free space, for example, is no reason not to start. */
    private suspend fun attempt(what: String, block: suspend () -> Unit) {
        runCatching { block() }.onFailure { Log.w("App", "Could not $what", it) }
    }
}
