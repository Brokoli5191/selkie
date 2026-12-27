package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.download.WIFI
import app.brokoli5191.selkie.engine.FakeGitHub
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.YtDlpReleases
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.settings.UpdateInterval
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.settings.YtDlpUpdates
import app.brokoli5191.selkie.settings.YtDlpUpdates.State
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.update.UpdateProblem
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class YtDlpUpdateViewModelTest {
    @get:Rule val github = FakeGitHub()
    @get:Rule val folder = TemporaryFolder()

    private val settings = fakeSettings()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val queue = TestQueue(TestScope())
    private val gate = YtDlpGate()
    private lateinit var installed: InstalledYtDlp
    private lateinit var viewModel: YtDlpUpdateViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        installed = InstalledYtDlp(File(folder.root, "engine/yt-dlp"))
        installed.replace(folder.newFile(), "2026.11.01")
        settings[Updates.Channel] = YtDlpChannel.Stable
        val http = OkHttpClient()
        val updater =
            YtDlpUpdater(
                http = http,
                releases = YtDlpReleases(http, github.project),
                installed = installed,
                gate = gate,
                folder = File(folder.root, "downloads"),
                starts = { true },
            )
        viewModel =
            YtDlpUpdateViewModel(
                updates =
                    YtDlpUpdates(
                        scope = scope,
                        settings = settings,
                        updater = updater,
                        installed = installed,
                        prepare = {},
                        isBusy = { false },
                        networks = flowOf(WIFI),
                    ),
                settings = settings,
                updater = updater,
                installed = installed,
                downloader = queue.downloader,
            )
    }

    @After
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun await(status: YtDlpStatus): YtDlpUpdateState = runBlocking {
        withTimeout(20.seconds) { viewModel.state.first { it.status == status } }
    }

    private fun status(
        result: State = State.Idle,
        isUpdating: Boolean = false,
        isDownloading: Boolean = false,
    ) = ytDlpStatus(result, isUpdating, isDownloading, lastCheck = 42)

    @Test
    fun `says what became of an update that somebody has asked for`() {
        assertEquals(YtDlpStatus.NotChecked(lastCheck = 42), status())
        assertEquals(YtDlpStatus.Checking, status(State.Running))
        assertEquals(YtDlpStatus.Current, status(State.UpToDate))
        assertEquals(YtDlpStatus.Updated, status(State.Updated))
        assertEquals(
            YtDlpStatus.Failed(UpdateProblem.PhoneFull),
            status(State.Failed(UpdateProblem.PhoneFull)),
        )
        assertEquals(YtDlpStatus.Current, status(State.UpToDate, isDownloading = true))
    }

    @Test
    fun `an update waits for the downloads that are running`() {
        assertEquals(YtDlpStatus.Updating, status(State.Running, isUpdating = true))
        assertEquals(
            YtDlpStatus.Waiting,
            status(State.Running, isUpdating = true, isDownloading = true),
        )
        // Also if it has begun by itself.
        assertEquals(YtDlpStatus.Updating, status(isUpdating = true))
    }

    @Test
    fun `the page follows an update from the tap to the end`() = runBlocking {
        github.publish("2026.12.12", "new")
        val process = CompletableDeferred<Unit>()
        queue.enqueue(1)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { gate.use { process.await() } }

        viewModel.update()
        assertEquals("2026.11.01", await(YtDlpStatus.Waiting).version)
        queue.finish(1)
        await(YtDlpStatus.Updating)
        process.complete(Unit)

        assertEquals("2026.12.12", await(YtDlpStatus.Updated).version)
    }

    @Test
    fun `another channel makes the last result worthless`() {
        github.publish("2026.11.01", "same")
        viewModel.update()
        await(YtDlpStatus.Current)

        viewModel.choose(YtDlpChannel.Nightly)

        assertEquals(YtDlpChannel.Nightly, settings[Updates.Channel])
        runBlocking {
            withTimeout(20.seconds) {
                viewModel.state.first { it.status is YtDlpStatus.NotChecked }
            }
        }
    }

    @Test
    fun `never is one of the intervals`() {
        assertEquals(UpdateInterval.Week, settings.ytDlpInterval)

        settings.ytDlpInterval = null
        assertNull(settings.ytDlpInterval)
        assertFalse(settings[Updates.YtDlp])

        settings.ytDlpInterval = UpdateInterval.Month
        assertEquals(UpdateInterval.Month, settings.ytDlpInterval)
        assertTrue(settings[Updates.YtDlp])
    }
}
