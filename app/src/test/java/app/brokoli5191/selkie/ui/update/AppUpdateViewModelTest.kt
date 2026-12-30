package app.brokoli5191.selkie.ui.update

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.end
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.AppUpdates.Apk
import app.brokoli5191.selkie.update.AppUpdates.Check
import app.brokoli5191.selkie.update.AppVersion
import app.brokoli5191.selkie.update.AvailableUpdate
import app.brokoli5191.selkie.update.FakeReleases
import app.brokoli5191.selkie.update.GitHubRelease
import app.brokoli5191.selkie.update.ReleaseAsset
import app.brokoli5191.selkie.update.UpdateProblem
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AppUpdateViewModelTest {
    @get:Rule val github = FakeReleases()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val settings = fakeSettings()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val queue = TestQueue(TestScope())
    private val pages = mutableListOf<AppUpdateViewModel>()

    @Before fun setUp() = Dispatchers.setMain(Dispatchers.Unconfined)

    @After
    fun tearDown() {
        pages.forEach { it.end() }
        scope.cancel()
        Dispatchers.resetMain()
    }

    /** As when somebody opens the page. */
    private fun open() =
        AppUpdateViewModel(
                updates =
                    AppUpdates(
                        context = context,
                        settings = settings,
                        client = github.client(),
                        installed = AppVersion(1, 0, 0),
                    ),
                settings = settings,
                appScope = scope,
                downloader = queue.downloader,
            )
            .also {
                pages += it
                it.lookOnce()
            }

    private fun AppUpdateViewModel.await(fits: (AppStatus) -> Boolean): AppUpdateState =
        runBlocking {
            withTimeout(20.seconds) { state.first { fits(it.status) } }
        }

    private val update =
        AvailableUpdate(
            version = AppVersion(1, 1, 0),
            release = GitHubRelease("v1.1.0"),
            asset = ReleaseAsset("Selkie-1.1.0-universal.apk", downloadUrl = "https://example.com"),
        )

    @Test
    fun `without a new version the last check decides`() {
        fun status(check: Check) =
            appStatus(check, null, Apk.Missing, lastCheck = 42, skipped = "1.1.0")

        assertEquals(AppStatus.NotChecked(lastCheck = 42), status(Check.NotYet))
        assertEquals(AppStatus.Checking, status(Check.Running))
        assertEquals(AppStatus.Current, status(Check.Done))
        assertEquals(
            AppStatus.CheckFailed(UpdateProblem.Offline),
            status(Check.Failed(UpdateProblem.Offline)),
        )
    }

    @Test
    fun `a new version stays in view whatever the next check says`() {
        for (check in listOf(Check.Running, Check.Done, Check.Failed(UpdateProblem.Refused))) {
            assertEquals(
                AppStatus.Outdated(update, Apk.Loading(3)),
                appStatus(check, update, Apk.Loading(3), lastCheck = 0, skipped = "1.0.9"),
            )
        }
    }

    @Test
    fun `only the version that was skipped is not offered`() {
        fun status(skipped: String) = appStatus(Check.Done, update, Apk.Ready, 0, skipped)

        assertEquals(AppStatus.Skipped(AppVersion(1, 1, 0)), status("1.1.0"))
        assertEquals(AppStatus.Outdated(update, Apk.Ready), status("1.1.0-rc1"))
        assertEquals(AppStatus.Outdated(update, Apk.Ready), status(""))
    }

    @Test
    fun `a version can be skipped, and that can be taken back`() {
        github.publish("1.1.0")
        val page = open()
        page.await { it is AppStatus.Outdated }

        assertEquals(AppVersion(1, 1, 0), page.skip())
        page.await { it is AppStatus.Skipped }

        page.undoSkip()
        page.await { it is AppStatus.Outdated }
        assertEquals(1, github.checks)
    }

    @Test
    fun `whoever looks for updates wants to see the skipped one as well`() {
        github.publish("1.1.0")
        settings[Memory.SkippedApp] = "1.1.0"
        val page = open()
        page.await { it is AppStatus.Skipped }

        page.look()

        page.await { it is AppStatus.Outdated }
        assertEquals("", settings[Memory.SkippedApp])
    }

    @Test
    fun `the switch for pre-releases does not bring it back`() {
        github.publish("1.1.0")
        settings[Memory.SkippedApp] = "1.1.0"
        val page = open()
        page.await { it is AppStatus.Skipped }

        page.offerPreReleases(true)
        runBlocking { withTimeout(20.seconds) { while (github.checks < 2) delay(10) } }

        page.await { it is AppStatus.Skipped }
        assertEquals("1.1.0", settings[Memory.SkippedApp])
    }

    @Test
    fun `the page looks by itself if the user wants that every day`() {
        github.publish("1.1.0")

        val page = open()

        val status = page.await { it is AppStatus.Outdated }.status as AppStatus.Outdated
        assertEquals("1.1.0", status.update.version.toString())
    }

    @Test
    fun `otherwise it waits for a tap`() {
        settings[Updates.App] = false
        settings[Memory.AppCheck] = 42

        val page = open()
        assertEquals(AppStatus.NotChecked(lastCheck = 42), page.state.value.status)
        assertEquals(0, github.checks)

        page.look()
        page.await { it == AppStatus.Current }
        assertEquals(1, github.checks)
    }

    @Test
    fun `it shows a version again that was downloaded before a restart`() {
        settings[Updates.App] = false
        github.publish("1.1.0")
        val file = File(context.cacheDir, "apk/latest.apk")
        file.parentFile!!.mkdirs()
        file.writeBytes(github.apk)

        val status = open().await { it is AppStatus.Outdated }.status as AppStatus.Outdated

        assertEquals(Apk.Ready, status.apk)
        assertEquals(0, github.downloads)
    }

    @Test
    fun `whoever wants pre-releases gets the present one at once`() {
        github.publish("1.1.0-rc1")
        settings[Updates.AppPreReleases] = false
        val page = open()
        page.await { it == AppStatus.Current }

        page.offerPreReleases(true)

        assertTrue(settings[Updates.AppPreReleases])
        page.await { it is AppStatus.Outdated }
    }

    @Test
    fun `it knows whether installing would stop a download`() {
        val page = open()
        assertFalse(page.state.value.isDownloading)

        queue.enqueue(1)

        val state = runBlocking {
            withTimeout(20.seconds) { page.state.first { it.isDownloading } }
        }
        assertTrue(state.isDownloading)
    }

    @Test
    fun `downloading begins with a tap and can be stopped`() {
        github.publish("1.1.0")
        val page = open()
        page.await { it is AppStatus.Outdated }

        page.download()
        page.await { it is AppStatus.Outdated && it.apk == Apk.Ready }
        page.cancelDownload()

        assertEquals(1, github.downloads)
        assertEquals(Apk.Ready, (page.state.value.status as AppStatus.Outdated).apk)
    }
}
