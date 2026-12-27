package app.brokoli5191.selkie

import android.content.Context
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.download.CommandRunner
import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.FileTaskStore
import app.brokoli5191.selkie.download.JobRunner
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.MediaRunner
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskRunner
import app.brokoli5191.selkie.download.TaskStore
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.engine.EngineSetup
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.ProcessRunner
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.engine.PythonYtDlp
import app.brokoli5191.selkie.engine.SystemProcessRunner
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.YtDlpReleases
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.media.decodesAv1
import app.brokoli5191.selkie.net.networkStates
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.MmkvSettingStore
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.YtDlpUpdates
import app.brokoli5191.selkie.storage.DeviceMediaLibrary
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel
import app.brokoli5191.selkie.ui.page.settings.network.CookiesViewModel
import app.brokoli5191.selkie.ui.page.videolist.VideoListViewModel
import app.brokoli5191.selkie.util.CELLULAR_DOWNLOAD
import app.brokoli5191.selkie.util.DatabaseUtil
import app.brokoli5191.selkie.util.NOTIFICATION
import app.brokoli5191.selkie.util.PreferenceUtil.booleanFlow
import app.brokoli5191.selkie.util.PreferenceUtil.getBoolean
import app.brokoli5191.selkie.util.RESTRICT_FILENAMES
import com.tencent.mmkv.MMKV
import java.io.File
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Everything that exists once in the app and how it fits together. */
fun appModule(context: Context, scope: CoroutineScope): Module = module {
    single { OkHttpClient() }
    single { CookieStore(context) }
    single { Settings(MmkvSettingStore(MMKV.defaultMMKV())) }
    single { DownloadSettings(context, cookies = get()) }
    single<Connections> { get<DownloadSettings>() }

    // The programs that do the work
    single { PythonRuntime(context) }
    single<ProcessRunner> { SystemProcessRunner() }
    single { YtDlpGate() }
    single { InstalledYtDlp(get<PythonRuntime>().ytDlp) }
    single { EngineSetup(context, ytDlp = get()) }
    single {
        PythonYtDlp(
            processes = get(),
            runtime = get(),
            gate = get(),
            cache = File(context.cacheDir, "yt-dlp"),
            prepare = { get<EngineSetup>().ensureReady() },
        )
    }
    single<YtDlp> { get<PythonYtDlp>() }
    single {
        YtDlpUpdater(
            http = get(),
            releases = YtDlpReleases(http = get()),
            installed = get(),
            gate = get(),
            folder = File(context.cacheDir, "yt-dlp-update"),
            starts = { get<PythonYtDlp>().starts(it) },
        )
    }
    single { YtDlpUpdates(updater = get(), setup = get(), downloader = get()) }

    // The queue
    single { YtDlpArguments(get<PythonRuntime>().certificates) { decodesAv1 } }
    single<MediaLibrary> { DeviceMediaLibrary(context) { get<DownloadSettings>().folders() } }
    single { TaskLogs(File(context.filesDir, "task-logs")) }
    single {
        MediaLookup(
            ytDlp = get(),
            arguments = get(),
            connections = get(),
            folder = File(context.cacheDir, "lookups"),
        )
    }
    single<TaskRunner> {
        JobRunner(
            media =
                MediaRunner(
                    ytDlp = get(),
                    arguments = get(),
                    connections = get(),
                    library = get(),
                    logs = get(),
                    knownInfo = get<MediaLookup>()::find,
                    remember = ::addToHistory,
                ),
            commands =
                CommandRunner(
                    ytDlp = get(),
                    arguments = get(),
                    connections = get(),
                    folder = get<DownloadSettings>()::commandFolder,
                    restrictFilenames = { RESTRICT_FILENAMES.getBoolean() },
                    library = get(),
                    logs = get(),
                    temporary = File(context.cacheDir, "commands"),
                ),
        )
    }
    single<TaskStore> { FileTaskStore(File(context.filesDir, "tasks.json")) }
    single {
        Downloader(
            scope = scope,
            runner = get(),
            store = get(),
            networks = context.networkStates(),
            mobileDataAllowed = CELLULAR_DOWNLOAD.booleanFlow(),
            isHeld = get<YtDlpUpdater>().holdsTasks,
        )
    }
    single { DownloadNotifications(context) { NOTIFICATION.getBoolean() } }
    single { QueueObserver(context, downloader = get(), notifications = get()) }

    viewModel { DownloadDialogViewModel(downloader = get(), lookup = get()) }
    viewModel { CookiesViewModel() }
    viewModel { VideoListViewModel() }
}

private suspend fun addToHistory(info: MediaInfo, files: List<String>) =
    DatabaseUtil.insertFiles(info, files)
