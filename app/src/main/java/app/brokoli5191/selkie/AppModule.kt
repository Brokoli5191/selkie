package app.brokoli5191.selkie

import android.content.Context
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.database.AppDatabase
import app.brokoli5191.selkie.download.CommandRunner
import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.FileTaskStore
import app.brokoli5191.selkie.download.JobRunner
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
import app.brokoli5191.selkie.engine.unpackEngine
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.media.decodesAv1
import app.brokoli5191.selkie.net.networkStates
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.MmkvSettingStore
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.YtDlpUpdates
import app.brokoli5191.selkie.storage.DeviceFolderAccess
import app.brokoli5191.selkie.storage.DeviceMediaLibrary
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.command.CommandsViewModel
import app.brokoli5191.selkie.ui.command.TemplateViewModel
import app.brokoli5191.selkie.ui.cookies.CookiesViewModel
import app.brokoli5191.selkie.ui.cookies.SignInViewModel
import app.brokoli5191.selkie.ui.history.HistoryViewModel
import app.brokoli5191.selkie.ui.home.HomeViewModel
import app.brokoli5191.selkie.ui.log.LogViewModel
import app.brokoli5191.selkie.ui.settings.AppUpdateViewModel
import app.brokoli5191.selkie.ui.settings.ArchiveViewModel
import app.brokoli5191.selkie.ui.settings.DownloadArchive
import app.brokoli5191.selkie.ui.settings.FoldersViewModel
import app.brokoli5191.selkie.ui.settings.TroubleshootingViewModel
import app.brokoli5191.selkie.ui.settings.YtDlpUpdateViewModel
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.update.AppUpdates
import com.tencent.mmkv.MMKV
import java.io.File
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Everything that exists once in the app and how it fits together. */
fun appModule(context: Context, scope: CoroutineScope): Module = module {
    /** For work that goes on whatever is on the screen. */
    single { scope }
    single { OkHttpClient() }
    single { CookieStore(context) }
    single { Settings(MmkvSettingStore(MMKV.defaultMMKV())) }
    single {
        DownloadSettings(
            settings = get(),
            cookies = get(),
            archive = File(context.filesDir, "archive.txt"),
        )
    }
    single<Connections> { get<DownloadSettings>() }

    // What was downloaded
    single { AppDatabase.open(context) }
    single { get<AppDatabase>().history() }
    single { get<AppDatabase>().commands() }
    single { get<AppDatabase>().cookieProfiles() }
    single { SavedFiles(context) }
    single { History(dao = get(), savedFiles = get()) }

    // The programs that do the work
    single { PythonRuntime(context) }
    single<ProcessRunner> { SystemProcessRunner() }
    single { YtDlpGate() }
    single { InstalledYtDlp(get<PythonRuntime>().ytDlp) }
    single { EngineSetup { unpackEngine(context, ytDlp = get()) } }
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
        val settings = get<Settings>()
        val history = get<History>()
        JobRunner(
            media =
                MediaRunner(
                    ytDlp = get(),
                    arguments = get(),
                    connections = get(),
                    library = get(),
                    logs = get(),
                    knownInfo = get<MediaLookup>()::find,
                    remember = { task, info, files ->
                        history.add(info, files, sharedUrl = task.ownUrl, taskId = task.id)
                    },
                ),
            commands =
                CommandRunner(
                    ytDlp = get(),
                    arguments = get(),
                    connections = get(),
                    folder = get<DownloadSettings>()::commandFolder,
                    restrictFilenames = { settings[Storage.PlainNames] },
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
            mobileDataAllowed = get<Settings>().flow(Connection.MobileData),
            isHeld = get<YtDlpUpdater>().holdsTasks,
            repair = get<YtDlpUpdates>(),
        )
    }
    single {
        val settings = get<Settings>()
        DownloadNotifications(context) { settings[Behavior.Notifications] }
    }
    single { QueueObserver(context, downloader = get(), notifications = get()) }

    // Updates and problems
    single {
        YtDlpUpdates(
            scope = scope,
            settings = get(),
            updater = get(),
            installed = get(),
            prepare = { get<EngineSetup>().ensureReady() },
            isBusy = { get<Downloader>().tasks.value.any { it.state.isRunning } },
            networks = context.networkStates(),
        )
    }
    single { AppUpdates(context, settings = get()) }
    single { Reports(ytDlp = get()) }

    viewModel { HomeViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel {
        SheetViewModel(
            get(),
            get(),
            get(),
            get(),
            get(),
            get<YtDlpUpdates>(),
            get<EngineSetup>().isSlow,
        )
    }
    viewModel { HistoryViewModel(get(), get(), get(), get()) }
    viewModel { CommandsViewModel(get()) }
    viewModel { (id: Int) -> TemplateViewModel(id, get()) }
    viewModel { (taskId: String) -> LogViewModel(taskId, get(), get()) }
    viewModel {
        FoldersViewModel(get(), get(), DeviceFolderAccess(context), get<History>().entries)
    }
    viewModel {
        ArchiveViewModel(
            archive = DownloadArchive(get<DownloadSettings>().archive),
            appScope = get(),
            history = get<History>().entries,
        )
    }
    viewModel { AppUpdateViewModel(get(), get(), get(), get()) }
    viewModel { YtDlpUpdateViewModel(get(), get(), get(), get(), get()) }
    viewModel { TroubleshootingViewModel(get(), get(), get(), get<PythonYtDlp>().cache) }
    viewModel { CookiesViewModel(get(), get(), get(), get()) }
    viewModel { (url: String) -> SignInViewModel(url, get(), get(), get(), get()) }
}
