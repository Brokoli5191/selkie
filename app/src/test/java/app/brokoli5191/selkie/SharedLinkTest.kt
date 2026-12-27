package app.brokoli5191.selkie

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.download.FakeConnections
import app.brokoli5191.selkie.download.FakeYtDlp
import app.brokoli5191.selkie.download.LinkLookup
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.history.FakeHistoryDao
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.QueueObserver
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class SharedLinkTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val queue = TestQueue()
    private val settings = fakeSettings()
    private val history =
        History(
            FakeHistoryDao(),
            SavedFiles(application),
            StandardTestDispatcher(queue.scheduler),
        )
    private var viewModel: SheetViewModel? = null

    @Before
    fun setUp() {
        // It turns its indicator until there is an answer, and Robolectric waits for the end.
        settings[Behavior.Preview] = false
        startKoin {
            modules(
                module {
                    single { settings }
                    single { QueueObserver(application, queue.downloader, notifications()) }
                    viewModel { createViewModel().also { viewModel = it } }
                },
            )
        }
    }

    @After
    fun tearDown() {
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
        )
    }

    private fun share(text: String) =
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    private fun open(
        intent: Intent,
        state: Bundle? = null,
    ): ActivityController<QuickDownloadActivity> =
        Robolectric.buildActivity(QuickDownloadActivity::class.java, intent).create(state)

    /** The links on the sheet, or null if there is no sheet for them. */
    private val offered: List<String>?
        get() {
            val state = viewModel?.state?.value ?: return null
            return state.links.takeIf { state.step == SheetState.Step.Options && !state.isDone }
        }

    private val queued: List<String>
        get() = queue.downloader.tasks.value.map { it.url }

    @Test
    fun `offers the links out of a shared text`() {
        open(share("Look: https://example.com/a and https://example.com/b"))

        assertEquals(listOf("https://example.com/a", "https://example.com/b"), offered)
    }

    @Test
    fun `offers a link that was opened`() {
        open(Intent(Intent.ACTION_VIEW, "https://example.com/a.mp4".toUri()))

        assertEquals(listOf("https://example.com/a.mp4"), offered)
    }

    @Test
    fun `closes at once if there is no link in the text`() {
        val controller = open(share("Hello"))

        assertTrue(controller.get().isFinishing)
        assertEquals(null, offered)
    }

    @Test
    fun `offers the link again if Android killed the process behind the sheet`() {
        open(share("https://example.com/a"), state = Bundle())

        assertEquals(listOf("https://example.com/a"), offered)
    }

    // The activity exists only once. If it is still open behind the other app, Android hands it the
    // second link through onNewIntent().
    @Test
    fun `offers the second link if the sheet for the first one is still open`() {
        val controller = open(share("https://example.com/a"))

        controller.newIntent(share("https://example.com/b"))

        assertEquals(listOf("https://example.com/b"), offered)
    }

    @Test
    fun `is gone after a rotation if the sheet was sliding out`() {
        val controller = open(share("https://example.com/a"))
        viewModel!!.download()

        controller.recreate()

        assertEquals(null, offered)
        assertTrue(controller.get().isFinishing)
        assertEquals(1, queued.size)
    }

    @Test
    fun `downloads at once if the user does not want to be asked`() {
        settings[Behavior.AskFirst] = false

        val controller = open(share("https://example.com/a"))
        queue.settle()

        assertEquals(listOf("https://example.com/a"), queued)
        assertTrue(controller.get().isFinishing)
    }

    @Test
    fun `opens the sheet nevertheless if the file is there already`() {
        settings[Behavior.AskFirst] = false
        val file = File(application.cacheDir, "Otters.mp4").apply { writeText("a") }
        val link = "https://example.com/a"
        val info = MediaInfo(webpageUrl = link, duration = 5)
        queue.scope.launch { history.add(info, listOf(file.path), link, taskId = "") }
        queue.settle()

        val controller = open(share(link))
        queue.settle()

        assertTrue(queued.isEmpty())
        assertFalse(controller.get().isFinishing)
        assertEquals(listOf(link), offered)
        assertEquals(null, ShadowToast.getLatestToast())
    }

    @Test
    fun `asks before it downloads unless the user wants something else`() {
        val controller = open(share("https://example.com/a"))
        queue.settle()

        assertTrue(queued.isEmpty())
        assertFalse(controller.get().isFinishing)
    }

    // Two entries with the same name in the list of apps would only confuse.
    @Test
    fun `there is one entry for shared links and it has the name of the app`() {
        val packages = application.packageManager
        val entries =
            packages.queryIntentActivities(share("https://example.com/a"), 0).filter {
                it.activityInfo.packageName == application.packageName
            }

        val activity = entries.single().activityInfo
        assertEquals(QuickDownloadActivity::class.java.name, activity.name)
        assertEquals(
            application.getString(R.string.app_name),
            activity.loadLabel(packages).toString(),
        )
    }

    // A transparent page that stays in the task of the app would bring the whole app to the front.
    @Test
    fun `the sheet is not part of the app's own task`() {
        val packages = application.packageManager
        fun taskOf(activity: Class<*>) =
            packages
                .getActivityInfo(
                    ComponentName(application, activity),
                    PackageManager.GET_META_DATA,
                )
                .taskAffinity

        assertFalse(taskOf(QuickDownloadActivity::class.java) == taskOf(MainActivity::class.java))
    }
}
