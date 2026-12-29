package app.brokoli5191.selkie

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskRunner
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.TaskStore
import app.brokoli5191.selkie.engine.EngineSetup
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.DownloadService
import app.brokoli5191.selkie.service.InterruptionWatch
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.service.video
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.ToolUpdates
import app.brokoli5191.selkie.settings.UpdateChecks
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.ui.command.CommandsViewModel
import app.brokoli5191.selkie.ui.command.TemplateViewModel
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.history.HistoryViewModel
import app.brokoli5191.selkie.ui.home.HomeViewModel
import app.brokoli5191.selkie.ui.log.LogViewModel
import app.brokoli5191.selkie.ui.settings.ArchiveViewModel
import app.brokoli5191.selkie.ui.settings.FoldersViewModel
import app.brokoli5191.selkie.ui.settings.ToolsViewModel
import app.brokoli5191.selkie.ui.settings.TroubleshootingViewModel
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.update.AppUpdateViewModel
import app.brokoli5191.selkie.update.AppUpdates
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
class AppStartTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    private val scope = CoroutineScope(SupervisorJob())

    private fun koinWith(others: Module = module {}): Koin {
        application.applicationInfo.nativeLibraryDir = "/data/app/selkie/lib"
        return koinApplication {
            allowOverride(true)
            modules(
                appModule(application, scope),
                // MMKV has no library for the JVM.
                module { single<Settings> { fakeSettings() } },
                others,
            )
        }
            .koin
    }

    @After fun tearDown() = scope.cancel()

    @Test
    fun `everything in the module can be created`() {
        val koin = koinWith()

        koin.get<Downloader>()
        koin.get<TaskRunner>()
        koin.get<TaskStore>()
        koin.get<YtDlp>()
        koin.get<YtDlpUpdater>()
        for (tool in Tool.entries) koin.get<ToolUpdates>(named(tool))
        koin.get<EngineSetup>()
        koin.get<MediaLibrary>()
        koin.get<MediaLookup>()
        koin.get<TaskLogs>()
        koin.get<CookieStore>()
        koin.get<DownloadSettings>()
        koin.get<DownloadNotifications>()
        koin.get<QueueObserver>()
        koin.get<InterruptionWatch>()
        koin.get<History>()
        koin.get<AppUpdates>()
        koin.get<UpdateChecks>()
        koin.get<Reports>()
        koin.get<HomeViewModel>()
        koin.get<SheetViewModel>()
        koin.get<HistoryViewModel>()
        koin.get<LogViewModel> { parametersOf("1") }
        koin.get<CommandsViewModel>()
        koin.get<TemplateViewModel> { parametersOf(0) }
        koin.get<FoldersViewModel>()
        koin.get<ArchiveViewModel>()
        koin.get<AppUpdateViewModel>()
        koin.get<ToolsViewModel>()
        koin.get<TroubleshootingViewModel>()
        koin.close()
    }

    // Until then, the files of every download would look as if they were left over.
    @Test
    fun `cleaning up at the start waits until the queue has been read`() = runBlocking {
        val hasTime = CountDownLatch(1)
        val store =
            object : TaskStore {
                override fun load(): List<Task> {
                    hasTime.await()
                    return listOf(video(state = TaskState.Canceled()).copy(id = "1"))
                }

                override fun save(tasks: List<Task>) = Unit
            }
        val koin =
            koinWith(
                module {
                    single<TaskStore> { store }
                    single { EngineSetup {} }
                },
            )
        val logs = File(application.filesDir, "task-logs").apply { mkdirs() }
        for (name in listOf("1.log", "gone.log")) File(logs, name).writeText("one")
        val answers = MediaLookup.folderIn(application).apply { mkdirs() }
        File(answers, "yesterday.json").apply { writeText("{}") }.setLastModified(1)
        val part = unfinishedFile(koin)

        val cleaning = scope.launch(Dispatchers.IO) { App().prepare(koin) }
        delay(500)
        assertEquals(2, logs.list()?.size)
        hasTime.countDown()
        cleaning.join()

        assertEquals(listOf("1.log"), logs.list()?.asList())
        assertEquals(emptyList<String>(), answers.list()?.asList())
        assertFalse(part.exists())
        koin.close()
    }

    @Test
    fun `nothing is deleted at the start while nobody can read the queue`() = runBlocking {
        val store =
            object : TaskStore {
                override val hasLostTasks = true

                override fun load() = emptyList<Task>()

                override fun save(tasks: List<Task>) = Unit
            }
        val koin =
            koinWith(
                module {
                    single<TaskStore> { store }
                    single { EngineSetup {} }
                },
            )
        val part = unfinishedFile(koin)

        App().prepare(koin)

        assertTrue(part.exists())
        koin.close()
    }

    /** Of a download that is not in the queue. */
    private fun unfinishedFile(koin: Koin): File =
        File(koin.get<DownloadSettings>().folders().temporary, "gone/film.part").apply {
            parentFile?.mkdirs()
            writeText("one")
        }

    @Test
    fun `the service declares what Android 14 demands`() {
        val packages = application.packageManager
        val service =
            packages.getServiceInfo(
                ComponentName(application, DownloadService::class.java),
                PackageManager.GET_META_DATA,
            )
        val permissions =
            packages
                .getPackageInfo(application.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
                .orEmpty()

        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            service.foregroundServiceType,
        )
        assertTrue("android.permission.FOREGROUND_SERVICE_SPECIAL_USE" in permissions)
        assertTrue("android.permission.WAKE_LOCK" in permissions)
    }

    // MMKV has no library for the JVM, just as on a phone where the APK for another processor was
    // installed. The report about the crash must not be lost in a second crash.
    @Test
    fun `a crash in the middle of the start is reported`() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        var reported: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, e -> reported = e }
        try {
            val app = App()
            ReflectionHelpers.callInstanceMethod<Unit>(
                app,
                "attachBaseContext",
                ClassParameter.from(Context::class.java, application),
            )
            val crash = runCatching { app.onCreate() }.exceptionOrNull()!!
            val handler = Thread.getDefaultUncaughtExceptionHandler()!!

            val second = runCatching {
                handler.uncaughtException(Thread.currentThread(), crash)
            }
                .exceptionOrNull()

            assertEquals(null, second)
            if (shadowOf(application).nextStartedActivity == null) assertSame(crash, reported)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }

    @Test
    fun `the notification channels follow the language of the phone`() {
        val notifications = DownloadNotifications(application) { true }
        startKoin { modules(module { single { notifications } }) }
        notifications.createChannels()
        val app = App()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ClassParameter.from(Context::class.java, application),
        )

        RuntimeEnvironment.setQualifiers("+de")
        app.onConfigurationChanged(application.resources.configuration)

        val channels = NotificationManagerCompat.from(application).notificationChannelsCompat
        stopKoin()
        assertTrue("$channels", channels.any { it.name == "Laufende Downloads" })
    }

    // The cleaning runs next to downloads that waited for a network and go on by themselves.
    @Test
    fun `cleaning up at the start leaves the cookies of a running download alone`() = runTest {
        val cookies = CookieStore(application)

        cookies.lend { copy ->
            cookies.deleteOldCopies()

            assertTrue(copy.exists())
        }
    }
}
