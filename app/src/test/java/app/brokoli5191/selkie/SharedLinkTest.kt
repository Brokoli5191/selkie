package app.brokoli5191.selkie

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.ConnectionSettings
import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.FakeYtDlp
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.Action
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.SheetState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.After
import org.junit.Assert.assertEquals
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

/** The activities are only created here. What they show needs settings that do not load on a PC. */
@RunWith(RobolectricTestRunner::class)
class SharedLinkTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val queue = TestQueue()
    private var viewModel: DownloadDialogViewModel? = null

    @Before
    fun setUp() {
        App.context = application
        // Canceled, so that nobody looks for updates.
        App.applicationScope = CoroutineScope(Job().apply { cancel() })
        startKoin {
            modules(
                module {
                    single { fakeSettings() }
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

    private fun createViewModel(): DownloadDialogViewModel {
        val connections =
            object : Connections {
                override suspend fun <T> use(block: suspend (ConnectionSettings) -> T): T =
                    block(ConnectionSettings())
            }
        val lookup =
            MediaLookup(
                ytDlp = FakeYtDlp { _, _ -> error("not here") },
                arguments = YtDlpArguments("") { false },
                connections = connections,
                folder = File(application.cacheDir, "lookups"),
            )
        return DownloadDialogViewModel(queue.downloader, lookup)
    }

    private fun share(text: String) =
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    private inline fun <reified T : Activity> open(
        intent: Intent,
        state: Bundle? = null,
    ): ActivityController<T> = Robolectric.buildActivity(T::class.java, intent).create(state)

    /** The links on the sheet, or null if there is no sheet for them. */
    private val offered: List<String>?
        get() =
            viewModel
                ?.takeUnless { it.isIdle }
                ?.let { it.sheetStateFlow.value as? SheetState.Configure }
                ?.urlList

    @Test
    fun `offers the link out of a shared text`() {
        open<QuickDownloadActivity>(share("Look at this: https://example.com/a"))

        assertEquals(listOf("https://example.com/a"), offered)
    }

    @Test
    fun `offers a link that was opened`() {
        open<QuickDownloadActivity>(
            Intent(Intent.ACTION_VIEW, "https://example.com/a.mp4".toUri()),
        )

        assertEquals(listOf("https://example.com/a.mp4"), offered)
    }

    @Test
    fun `closes at once if there is no link in the text`() {
        val controller = open<QuickDownloadActivity>(share("Hello"))

        assertTrue(controller.get().isFinishing)
        assertEquals(null, offered)
    }

    @Test
    fun `offers the link again if Android killed the process behind the sheet`() {
        open<QuickDownloadActivity>(share("https://example.com/a"), state = Bundle())

        assertEquals(listOf("https://example.com/a"), offered)
    }

    // The activity exists only once. If it is still open behind the other app, Android hands it the
    // second link through onNewIntent().
    @Test
    fun `offers the second link if the sheet for the first one is still open`() {
        val controller = open<QuickDownloadActivity>(share("https://example.com/a"))

        controller.newIntent(share("https://example.com/b"))

        assertEquals(listOf("https://example.com/b"), offered)
    }

    @Test
    fun `the main screen offers a link while it is open`() {
        val controller = open<MainActivity>(Intent(Intent.ACTION_MAIN))

        controller.newIntent(share("https://example.com/a"))

        assertEquals(listOf("https://example.com/a"), offered)
    }

    @Test
    fun `the main screen offers a link that opened the app`() {
        open<MainActivity>(share("https://example.com/a"))

        assertEquals(listOf("https://example.com/a"), offered)
    }

    @Test
    fun `the main screen offers nothing if there is no link in the text`() {
        val controller = open<MainActivity>(Intent(Intent.ACTION_MAIN))

        controller.newIntent(share("Hello"))

        assertEquals(null, offered)
    }

    @Test
    fun `a new link replaces the one on the sheet`() {
        val controller = open<MainActivity>(Intent(Intent.ACTION_MAIN))
        controller.newIntent(share("https://example.com/a"))
        viewModel?.postAction(Action.HideSheet)

        controller.newIntent(share("https://example.com/b"))

        assertEquals(listOf("https://example.com/b"), offered)
    }
}
