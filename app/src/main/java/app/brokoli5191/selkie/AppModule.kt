package app.brokoli5191.selkie

import android.content.Context
import android.net.Uri
import android.widget.Toast
import app.brokoli5191.selkie.backup.BackupDocuments
import app.brokoli5191.selkie.backup.Backups
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.cookies.Websites
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.database.AppDatabase
import app.brokoli5191.selkie.database.CommandDao
import app.brokoli5191.selkie.database.DatabaseWrites
import app.brokoli5191.selkie.download.CommandRunner
import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.DeviceSpaceMeter
import app.brokoli5191.selkie.download.DownloadArchive
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.FileTaskStore
import app.brokoli5191.selkie.download.JobRunner
import app.brokoli5191.selkie.download.LinkLookup
import app.brokoli5191.selkie.download.LiveRunner
import app.brokoli5191.selkie.download.LookupRetries
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.MediaRunner
import app.brokoli5191.selkie.download.PartDownloader
import app.brokoli5191.selkie.download.PostRunner
import app.brokoli5191.selkie.download.Recordings
import app.brokoli5191.selkie.download.Remember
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
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.YtDlpReleases
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.engine.startsPython
import app.brokoli5191.selkie.engine.unpackEngine
import app.brokoli5191.selkie.gallery.GalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.GalleryDlInstaller
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.PyPi
import app.brokoli5191.selkie.gallery.PythonGalleryDl
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.media.decodesAv1
import app.brokoli5191.selkie.net.LocalNetwork
import app.brokoli5191.selkie.net.ProxyCheck
import app.brokoli5191.selkie.net.networkStates
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.InterruptionWatch
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.MmkvSettingStore
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.ToolUpdates
import app.brokoli5191.selkie.settings.UpdateChecks
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.settings.inChosenLanguage
import app.brokoli5191.selkie.storage.DeviceFolderAccess
import app.brokoli5191.selkie.storage.DeviceMediaLibrary
import app.brokoli5191.selkie.storage.FolderAccess
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.storage.StorageSpace
import app.brokoli5191.selkie.ui.backup.BackupViewModel
import app.brokoli5191.selkie.ui.backup.RestoreViewModel
import app.brokoli5191.selkie.ui.command.CommandsViewModel
import app.brokoli5191.selkie.ui.command.TemplateViewModel
import app.brokoli5191.selkie.ui.cookies.CookiesViewModel
import app.brokoli5191.selkie.ui.cookies.SignInViewModel
import app.brokoli5191.selkie.ui.history.HistoryViewModel
import app.brokoli5191.selkie.ui.home.HomeViewModel
import app.brokoli5191.selkie.ui.log.LogViewModel
import app.brokoli5191.selkie.ui.settings.ArchiveViewModel
import app.brokoli5191.selkie.ui.settings.FolderChoices
import app.brokoli5191.selkie.ui.settings.FoldersViewModel
import app.brokoli5191.selkie.ui.settings.ToolsViewModel
import app.brokoli5191.selkie.ui.settings.TroubleshootingViewModel
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.update.AppUpdateViewModel
import app.brokoli5191.selkie.update.AppUpdates
import com.tencent.mmkv.MMKV
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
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
    factory<FolderAccess> { DeviceFolderAccess(context) }
    single { History(dao = get(), savedFiles = get()) }
    single { DownloadArchive(get<DownloadSettings>().archive) }
    single { Websites(store = get(), profiles = get()) }
    single { Backups(get(), get(), get(), get(), get(), get()) }
    single { BackupDocuments(context.contentResolver) }

    // The programs that do the work
    single { PythonRuntime(context) }
    single<ProcessRunner> { SystemProcessRunner() }
    single { YtDlpGate() }
    single { InstalledYtDlp(get<PythonRuntime>().ytDlp) }
    single {
        EngineSetup(
            startsPython = { startsPython(get(), get()) },
            unpackAgain = { unpackEngine(context, get(), get(), isDamaged = true) },
            unpack = { unpackEngine(context, get(), get()) },
        )
    }
    single {
        PythonYtDlp(
            processes = get(),
            runtime = get(),
            gate = get(),
            cache = File(context.cacheDir, "yt-dlp"),
            // Android empties it with every update of the app, and "Clear the cache" leaves it
            // alone.
            compiled = File(context.codeCacheDir, "yt-dlp"),
            setup = get(),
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
            tryOut = { get<PythonYtDlp>().tryOut(it) },
        )
    }

    // The program for pictures, which nobody has to install
    single { InstalledGalleryDl(File(context.noBackupFilesDir, "gallery-dl")) }
    single {
        PythonGalleryDl(
            processes = get(),
            runtime = get(),
            installed = get(),
            gate = get(),
            setup = get(),
        )
    }
    single<GalleryDl> { get<PythonGalleryDl>() }
    single {
        GalleryDlInstaller(
            http = get(),
            pyPi = PyPi(http = get()),
            installed = get(),
            python = get<PythonGalleryDl>(),
            folder = File(context.cacheDir, "gallery-dl-update"),
        )
    }
    single {
        GalleryDlArguments(
            ffmpeg = get<PythonRuntime>().ffmpeg,
            cache = File(get<InstalledGalleryDl>().home, "cache.sqlite3"),
        )
    }
    single { PostLookup(galleryDl = get(), arguments = get(), connections = get()) }

    // The queue
    single { YtDlpArguments(get<PythonRuntime>().certificates) { decodesAv1 } }
    single<MediaLibrary> { DeviceMediaLibrary(context) { get<DownloadSettings>().folders() } }
    single { StorageSpace(context) { get<DownloadSettings>().folders() } }
    single { TaskLogs(File(context.filesDir, "task-logs")) }
    val isOnline = suspend { context.networkStates().first().isConnected }
    single { LookupRetries(isOnline) }
    single {
        MediaLookup(
            ytDlp = get(),
            arguments = get(),
            connections = get(),
            retries = get(),
            folder = MediaLookup.folderIn(context),
        )
    }
    single {
        PartDownloader(
            galleryDl = get(),
            arguments = get(),
            connections = get(),
            isOnline = isOnline,
        )
    }
    single { LocalNetwork(context, settings = get()) }
    single { ProxyCheck(settings = get(), isOnline) }
    single {
        LinkLookup(
            media = get(),
            posts = get(),
            isBlocked = get<LocalNetwork>()::blocks,
            isProxyOut = get<ProxyCheck>()::isUnreachable,
        )
    }
    single<TaskRunner> {
        val history = get<History>()
        val remember: Remember = { task, info, files, missing ->
            history.add(info, files, sharedUrl = task.ownUrl, taskId = task.id, missing)
        }
        val media =
            MediaRunner(
                ytDlp = get(),
                arguments = get(),
                connections = get(),
                retries = get(),
                images = get(),
                library = get(),
                logs = get(),
                knownInfo = get<MediaLookup>()::find,
                remember = remember,
            )
        JobRunner(
            logs = get(),
            savedMedia = history::savedMedia,
            sizeOf = get<SavedFiles>()::size,
            isBlocked = get<LocalNetwork>()::blocks,
            isProxyOut = get<ProxyCheck>()::isUnreachable,
            media =
                LiveRunner(
                    media = media,
                    recordings =
                        Recordings(
                            processes = get(),
                            runtime = get(),
                            prepare = { get<EngineSetup>().ensureReady() },
                        ),
                    library = get(),
                    logs = get(),
                    isOnline = isOnline,
                    remember = remember,
                ),
            posts =
                PostRunner(
                    lookup = get(),
                    downloader = get(),
                    library = get(),
                    logs = get(),
                    remember = remember,
                ),
            commands = get<CommandRunner>(),
        )
    }
    single {
        val settings = get<Settings>()
        CommandRunner(
            ytDlp = get(),
            arguments = get(),
            connections = get(),
            folder = get<DownloadSettings>()::commandFolder,
            restrictFilenames = { settings[Storage.PlainNames] },
            library = get(),
            logs = get(),
            temporary = File(context.cacheDir, "commands"),
            savedCommand = get<CommandDao>()::template,
        )
    }
    single<TaskStore> { FileTaskStore(FileTaskStore.fileIn(context)) }
    single {
        Downloader(
            scope = scope,
            runner = get(),
            store = get(),
            networks = context.networkStates(),
            mobileDataAllowed = get<Settings>().flow(Connection.MobileData),
            isHeld = get<YtDlpUpdater>().holdsTasks,
            repairOf = { get<ToolUpdates>(named(it)) },
            isSettingUp = get<EngineSetup>().isSlow,
            spaceMeter = DeviceSpaceMeter(space = get(), library = get()),
        )
    }
    single {
        val settings = get<Settings>()
        DownloadNotifications(context) { settings[Behavior.Notifications] }
    }
    single {
        QueueObserver(
            context,
            downloader = get(),
            notifications = get(),
            onQueueEmpty = { get<UpdateChecks>().onQueueEmpty() },
        )
    }
    single { InterruptionWatch(context, downloader = get(), notifications = get()) }

    // Updates and problems
    single(named(Tool.YtDlp)) {
        val settings = get<Settings>()
        ToolUpdates(
            tool = Tool.YtDlp,
            scope = scope,
            settings = settings,
            installed = get<InstalledYtDlp>().version,
            prepare = { get<EngineSetup>().ensureReady() },
            allowUnpacking = get<EngineSetup>()::allowUnpacking,
            installNewest = { get<YtDlpUpdater>().update(settings[Updates.Channel]) },
            isBusy = { get<Downloader>().tasks.value.any { it.state.isRunning } },
            networks = context.networkStates(),
        )
    }
    single(named(Tool.GalleryDl)) {
        ToolUpdates(
            tool = Tool.GalleryDl,
            scope = scope,
            settings = get(),
            installed = get<InstalledGalleryDl>().version,
            allowUnpacking = get<EngineSetup>()::allowUnpacking,
            installNewest = get<GalleryDlInstaller>()::install,
            // It gets a folder of its own, so nobody has to wait.
            isBusy = { false },
            networks = context.networkStates(),
        )
    }
    single { AppUpdates(context, settings = get()) }
    single {
        UpdateChecks(scope, updatesOf = { get<ToolUpdates>(named(it)) }, app = get())
    }
    single { Reports(ytDlp = get(), galleryDl = get()) }

    single {
        DatabaseWrites {
            val text = context.inChosenLanguage().getString(R.string.phone_is_full)
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }
    viewModel {
        HomeViewModel(get(), get(), get(), get(), get(), get(), library = get(), writes = get())
    }
    viewModel {
        SheetViewModel(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            { get<ToolUpdates>(named(it)) },
            context.networkStates(),
            get<EngineSetup>().isSlow,
            get<StorageSpace>()::free,
        )
    }
    viewModel { HistoryViewModel(get(), get(), get(), get(), writes = get()) }
    viewModel { CommandsViewModel(get(), get()) }
    viewModel { (id: Int) -> TemplateViewModel(id, get(), get()) }
    viewModel { (taskId: String) -> LogViewModel(taskId, get(), get()) }
    viewModel { FoldersViewModel(get(), get(), get(), get<History>().entries) }
    viewModel {
        ArchiveViewModel(
            archive = get(),
            appScope = get(),
            history = get<History>().entries,
        )
    }
    viewModel { AppUpdateViewModel(get(), get(), get(), get()) }
    viewModel {
        ToolsViewModel({ get<ToolUpdates>(named(it)) }, get(), get(), get(), get(), get())
    }
    viewModel { TroubleshootingViewModel(get(), get(), get(), get<PythonYtDlp>().cache) }
    viewModel { BackupViewModel(get(), get(), get(), get()) }
    viewModel { (file: Uri) ->
        RestoreViewModel(
            file = file,
            appScope = get(),
            backups = get(),
            documents = get(),
            foldersIn = { settings, scope ->
                val archive = get<DownloadSettings>().archive
                FolderChoices(
                    settings = settings,
                    downloadSettings = DownloadSettings(settings, get(), archive),
                    access = get(),
                    history = get<History>().entries,
                    scope = scope,
                )
            },
            tellLater = { wasRestored ->
                val text =
                    if (wasRestored) R.string.restore_done else R.string.restore_failed_unseen
                Toast.makeText(context.inChosenLanguage(), text, Toast.LENGTH_LONG).show()
            },
        )
    }
    viewModel { CookiesViewModel(get(), get(), get(), get(), get()) }
    viewModel { (url: String) -> SignInViewModel(url, get(), get(), get(), get(), get()) }
}
