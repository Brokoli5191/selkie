package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.download.WIFI
import app.brokoli5191.selkie.download.failure
import app.brokoli5191.selkie.engine.DoesNotStartException
import app.brokoli5191.selkie.engine.FakeGitHub
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.YtDlpReleases
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.gallery.InstalledPackage
import app.brokoli5191.selkie.settings.ToolUpdates
import app.brokoli5191.selkie.settings.UpdateInterval
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.end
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
import kotlinx.coroutines.flow.StateFlow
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
class ToolsViewModelTest {
    @get:Rule val github = FakeGitHub()
    @get:Rule val folder = TemporaryFolder()

    private val settings = fakeSettings()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val queue = TestQueue(TestScope())
    private val gate = YtDlpGate()
    private lateinit var installedYtDlp: InstalledYtDlp
    private lateinit var installedGalleryDl: InstalledGalleryDl

    /** What happens when somebody installs gallery-dl. */
    private var installGalleryDl: suspend () -> Boolean = {
        installedGalleryDl.replace(listOf(InstalledPackage("gallery-dl", "1.32.23", ""))) {
            it.mkdirs()
        }
        true
    }
    private lateinit var viewModel: ToolsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        installedYtDlp = InstalledYtDlp(File(folder.root, "engine/yt-dlp"))
        installedYtDlp.replace(folder.newFile(), "2026.11.01")
        installedGalleryDl = InstalledGalleryDl(File(folder.root, "gallery-dl"))
        settings[Updates.Channel] = YtDlpChannel.Stable
        val http = OkHttpClient()
        val updater =
            YtDlpUpdater(
                http = http,
                releases = YtDlpReleases(http, github.project),
                installed = installedYtDlp,
                gate = gate,
                folder = File(folder.root, "downloads"),
                tryOut = { ProcessOutput(0) },
            )
        val updates =
            mapOf(
                Tool.YtDlp to
                    updatesOf(Tool.YtDlp, installedYtDlp.version) {
                        updater.update(settings[Updates.Channel])
                    },
                Tool.GalleryDl to
                    updatesOf(Tool.GalleryDl, installedGalleryDl.version) { installGalleryDl() },
            )
        viewModel =
            ToolsViewModel(
                updatesOf = updates::getValue,
                settings = settings,
                updater = updater,
                installedYtDlp = installedYtDlp,
                installedGalleryDl = installedGalleryDl,
                downloader = queue.downloader,
                // Nothing may still be deleted when a test ends and takes its folder with it.
                dispatcher = Dispatchers.Unconfined,
            )
    }

    @After
    fun tearDown() {
        viewModel.end()
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun updatesOf(
        tool: Tool,
        installed: StateFlow<String?>,
        installNewest: suspend () -> Boolean,
    ) =
        ToolUpdates(
            tool = tool,
            scope = scope,
            settings = settings,
            installed = installed,
            installNewest = installNewest,
            isBusy = { false },
            networks = flowOf(WIFI),
        )

    private fun StateFlow<ToolState>.await(status: ToolStatus): ToolState = runBlocking {
        withTimeout(20.seconds) { first { it.status == status } }
    }

    @Test
    fun `nobody has looked for a new version yet`() {
        val status = ToolStatus.NotChecked(lastCheck = 0)

        assertEquals(ToolState("2026.11.01", status), viewModel.ytDlp.value)
        assertEquals(ToolState(null, status), viewModel.galleryDl.value)
    }

    @Test
    fun `the page follows an update of yt-dlp from the tap to the end`() = runBlocking {
        github.publish("2026.12.12", "new")
        val process = CompletableDeferred<Unit>()
        queue.enqueue(1)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { gate.use { process.await() } }

        viewModel.update(Tool.YtDlp)
        assertEquals("2026.11.01", viewModel.ytDlp.await(ToolStatus.Waiting).version)
        queue.finish(1)
        viewModel.ytDlp.await(ToolStatus.Updating)
        process.complete(Unit)

        assertEquals("2026.12.12", viewModel.ytDlp.await(ToolStatus.Updated).version)
        viewModel.update(Tool.YtDlp)
        assertEquals("2026.12.12", viewModel.ytDlp.await(ToolStatus.Current).version)
    }

    @Test
    fun `a download that waits for the new yt-dlp does not hold it up`() = runBlocking {
        github.publish("2026.12.12", "new")
        val process = CompletableDeferred<Unit>()
        queue.repair.isAllowed = true
        queue.enqueue(1)
        queue.finish(1, failure(ErrorCategory.ExtractorBroken))
        scope.launch(start = CoroutineStart.UNDISPATCHED) { gate.use { process.await() } }

        viewModel.update(Tool.YtDlp)

        viewModel.ytDlp.await(ToolStatus.Updating)
        process.complete(Unit)
        viewModel.ytDlp.await(ToolStatus.Updated)
        Unit
    }

    @Test
    fun `an update that does not work says why`() {
        github.goOffline()

        viewModel.update(Tool.YtDlp)

        val failed = viewModel.ytDlp.await(ToolStatus.Failed(UpdateProblem.Offline))
        assertEquals("2026.11.01", failed.version)
    }

    @Test
    fun `another channel makes the last result worthless`() {
        github.publish("2026.11.01", "same")
        viewModel.update(Tool.YtDlp)
        viewModel.ytDlp.await(ToolStatus.Current)

        viewModel.choose(YtDlpChannel.Nightly)

        assertEquals(YtDlpChannel.Nightly, settings[Updates.Channel])
        runBlocking {
            withTimeout(20.seconds) {
                viewModel.ytDlp.first { it.status is ToolStatus.NotChecked }
            }
        }
    }

    @Test
    fun `gallery-dl comes and goes as somebody wants`() {
        val download = CompletableDeferred<Unit>()
        val install = installGalleryDl
        installGalleryDl = {
            download.await()
            install()
        }

        viewModel.update(Tool.GalleryDl)
        assertNull(viewModel.galleryDl.await(ToolStatus.Checking).version)
        // Downloads have no reason to wait for it.
        assertTrue(viewModel.ytDlp.value.status is ToolStatus.NotChecked)
        download.complete(Unit)
        assertEquals("1.32.23", viewModel.galleryDl.await(ToolStatus.Installed).version)

        viewModel.removeGalleryDl()
        runBlocking {
            withTimeout(20.seconds) { viewModel.galleryDl.first { it.version == null } }
        }
        assertTrue(viewModel.galleryDl.value.status is ToolStatus.NotChecked)
    }

    @Test
    fun `a gallery-dl that does not start is not there`() {
        val problem = DoesNotStartException("gallery-dl 1.32.23", ProcessOutput(1))
        installGalleryDl = { throw problem }

        viewModel.update(Tool.GalleryDl)

        val failed = ToolStatus.Failed(UpdateProblem.DoesNotStart(problem.message.orEmpty()))
        assertNull(viewModel.galleryDl.await(failed).version)
    }

    @Test
    fun `never is one of the intervals`() {
        assertEquals(UpdateInterval.Week, settings.toolInterval)

        settings.toolInterval = null
        assertNull(settings.toolInterval)
        assertFalse(settings[Updates.Automatic])

        settings.toolInterval = UpdateInterval.Month
        assertEquals(UpdateInterval.Month, settings.toolInterval)
        assertTrue(settings[Updates.Automatic])
    }
}
