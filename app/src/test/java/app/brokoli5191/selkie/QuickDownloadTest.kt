package app.brokoli5191.selkie

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.download.FakeConnections
import app.brokoli5191.selkie.download.FakeYtDlp
import app.brokoli5191.selkie.download.LinkLookup
import app.brokoli5191.selkie.download.LookupRetries
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.history.FakeHistoryDao
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.InterruptionWatch
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

/** The sheet on top of another app, with everything behind it that it needs. */
@RunWith(RobolectricTestRunner::class)
abstract class QuickDownloadTest {
    protected val application: Application = ApplicationProvider.getApplicationContext()
    protected val queue = TestQueue()
    protected val settings = fakeSettings()
    protected val history =
        History(
            FakeHistoryDao(),
            SavedFiles(application),
            StandardTestDispatcher(queue.scheduler),
        )
    protected var viewModel: SheetViewModel? = null
        private set

    private val opened = mutableListOf<ActivityController<*>>()

    /** The links on the sheet, or null if there is no sheet for them. */
    protected val offered: List<String>?
        get() {
            val state = viewModel?.state?.value ?: return null
            return state.links.takeIf { state.step == SheetState.Step.Options && !state.isDone }
        }

    protected val queued: List<String>
        get() = queue.downloader.tasks.value.map { it.url }

    @Before
    fun startApp() {
        // It turns its indicator until there is an answer, and Robolectric waits for the end.
        settings[Behavior.Preview] = false
        // Until the queue has read its file, a download is only noted.
        queue.settle()
        startKoin {
            modules(
                module {
                    single { settings }
                    single { notifications() }
                    single {
                        QueueObserver(application, queue.downloader, notifications(), {})
                    }
                    single { InterruptionWatch(application, queue.downloader, notifications()) }
                    viewModel { createViewModel().also { viewModel = it } }
                },
            )
        }
    }

    /** What the window shows only follows after some frames. */
    protected fun settle() {
        queue.settle()
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        queue.settle()
    }

    @After
    fun stopApp() {
        opened.forEach(ActivityController<*>::close)
        stopKoin()
        queue.close()
    }

    private fun notifications() = DownloadNotifications(application) { true }

    private fun createViewModel(): SheetViewModel {
        val archive = File(application.cacheDir, "archive")
        val media =
            MediaLookup(
                ytDlp = FakeYtDlp { _, _ -> error("not here") },
                arguments = YtDlpArguments("") { false },
                connections = FakeConnections(),
                retries = LookupRetries({ true }),
                folder = File(application.cacheDir, "lookups"),
            )
        val posts =
            PostLookup(
                FakeGalleryDl { error("not here") },
                GalleryDlArguments("ffmpeg", application.cacheDir),
                FakeConnections(),
            )
        return SheetViewModel(
            lookup = LinkLookup(media, posts),
            downloader = queue.downloader,
            settings = settings,
            downloadSettings = DownloadSettings(settings, CookieStore(application), archive),
            commands = FakeCommandDao(),
            history = history,
            repairOf = { queue.repair },
            networks = queue.network,
            measureSpace = { queue.freeSpace },
        )
    }

    protected fun share(text: String): Intent =
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    protected fun open(
        intent: Intent,
        state: Bundle? = null,
    ): ActivityController<QuickDownloadActivity> =
        Robolectric.buildActivity(QuickDownloadActivity::class.java, intent)
            .also(opened::add)
            .create(state)
}
