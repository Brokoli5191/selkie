package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.download.MOBILE_DATA
import app.brokoli5191.selkie.download.OFFLINE
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.WIFI
import app.brokoli5191.selkie.engine.DoesNotStartException
import app.brokoli5191.selkie.engine.FakeGitHub
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.NotUnpackedException
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.YtDlpReleases
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.DamagedException
import app.brokoli5191.selkie.net.RefusedException
import app.brokoli5191.selkie.settings.ToolUpdates.State
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.update.UpdateProblem
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ToolUpdatesTest {
    @get:Rule val github = FakeGitHub()
    @get:Rule val folder = TemporaryFolder()

    private val settings = fakeSettings()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val network = MutableStateFlow(WIFI)
    private var isBusy = false
    private var now = 1_800_000_000_000
    /** The check whether a new version runs on this phone. */
    private var starts: suspend () -> Boolean = { true }
    private var mayUnpack = false
    private lateinit var installed: InstalledYtDlp
    private lateinit var updates: ToolUpdates

    @Before
    fun setUp() {
        installed = InstalledYtDlp(File(folder.root, "engine/yt-dlp"))
        installed.replace(folder.newFile(), "2026.11.01")
        settings[Updates.Channel] = YtDlpChannel.Stable
        val http = OkHttpClient()
        val updater =
            YtDlpUpdater(
                http = http,
                releases = YtDlpReleases(http, github.project),
                installed = installed,
                gate = YtDlpGate(),
                folder = File(folder.root, "downloads"),
                tryOut = { ProcessOutput(if (starts()) 0 else 1, stderr = "Bad CPU type") },
            )
        updates =
            updatesOf(Tool.YtDlp, installed.version) { updater.update(settings[Updates.Channel]) }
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
            allowUnpacking = { mayUnpack = true },
            installNewest = installNewest,
            isBusy = { isBusy },
            networks = network,
            now = { now },
        )

    @After fun tearDown() = scope.cancel()

    /** Updates as if somebody had tapped on the button. */
    private fun start(): State = runBlocking {
        updates.start()
        withTimeout(20.seconds) { updates.state.first { it != State.Running } }
    }

    private fun updateIfDue() = runBlocking {
        withTimeout(20.seconds) { updates.updateIfDue() }
    }

    @Test
    fun `says what became of an update`() {
        assertEquals(State.Idle, updates.state.value)
        github.publish("2026.12.12", "new")

        assertEquals(State.Updated, start())
        assertEquals("2026.12.12", installed.version.value)
        assertEquals(now, settings[Memory.lastUpdate(Tool.YtDlp)])
        assertEquals(State.UpToDate, start())
    }

    @Test
    fun `the first installation is not an update`() {
        val version = MutableStateFlow<String?>(null)
        updates = updatesOf(Tool.GalleryDl, version) { version.compareAndSet(null, "1.32.23") }

        assertEquals(State.Installed, start())
        assertEquals(State.UpToDate, start())
    }

    @Test
    fun `says why an update did not work`() {
        github.publish("2026.12.12", "new")
        starts = { false }
        assertEquals(
            State.Failed(
                UpdateProblem.DoesNotStart(
                    "yt-dlp 2026.12.12 does not start on this device (exit code 1)\nBad CPU type",
                ),
            ),
            start(),
        )

        github.goOffline()
        assertEquals(State.Failed(UpdateProblem.Offline), start())
        assertEquals("2026.11.01", installed.version.value)
        assertEquals(0L, settings[Memory.lastUpdate(Tool.YtDlp)])
    }

    @Test
    fun `GitHub can refuse`() {
        // There are no releases at all.
        assertEquals(State.Failed(UpdateProblem.Refused), start())
    }

    @Test
    fun `a second tap does not start a second update`() {
        github.publish("2026.12.12", "new")
        val check = CompletableDeferred<Boolean>()
        starts = { check.await() }

        updates.start()
        updates.start()
        assertEquals(State.Running, updates.state.value)
        check.complete(true)

        runBlocking { withTimeout(20.seconds) { updates.state.first { it == State.Updated } } }
        assertEquals("The checksum and the file", 2, github.fetched.size)
    }

    @Test
    fun `takes the kind of versions that the user wants`() {
        github.publish("2026.12.12", "stable")
        github.publish("2026.12.20.232717", "nightly", YtDlpChannel.Nightly)

        settings[Updates.Channel] = YtDlpChannel.Nightly
        start()

        assertEquals("2026.12.20.232717", installed.version.value)
    }

    @Test
    fun `the result of the other channel can be forgotten`() {
        github.publish("2026.11.01", "same")
        start()

        updates.forgetResult()

        assertEquals(State.Idle, updates.state.value)
    }

    @Test
    fun `what an update finds is worth nothing to somebody who has changed the channel`() {
        github.publish("2026.12.12", "new")
        val check = CompletableDeferred<Boolean>()
        starts = { check.await() }
        updates.start()

        updates.forgetResult()
        assertEquals(State.Running, updates.state.value)
        check.complete(true)

        runBlocking { withTimeout(20.seconds) { updates.state.first { it != State.Running } } }
        assertEquals(State.Idle, updates.state.value)
        assertEquals("2026.12.12", installed.version.value)
    }

    @Test
    fun `updates by itself when the time has come`() {
        github.publish("2026.11.02", "newer")
        updateIfDue()
        assertEquals("2026.11.02", installed.version.value)

        github.publish("2026.12.12", "even newer")
        now += 6.days.inWholeMilliseconds
        updateIfDue()
        assertEquals("2026.11.02", installed.version.value)

        now += 1.days.inWholeMilliseconds
        updateIfDue()
        assertEquals("2026.12.12", installed.version.value)
        assertEquals(State.Idle, updates.state.value)
    }

    @Test
    fun `waits as long as the user wants`() {
        github.publish("2026.12.12", "new")
        val tooEarly =
            mapOf(
                UpdateInterval.Day to 23.hours,
                UpdateInterval.Week to 6.days,
                UpdateInterval.Month to 29.days,
            )
        for ((interval, age) in tooEarly) {
            settings[Updates.Interval] = interval
            settings[Memory.lastUpdate(Tool.YtDlp)] = now - age.inWholeMilliseconds
            updateIfDue()
            assertEquals("$interval", "2026.11.01", installed.version.value)
        }

        settings[Memory.lastUpdate(Tool.YtDlp)] = now - 31.days.inWholeMilliseconds
        updateIfDue()
        assertEquals("2026.12.12", installed.version.value)
    }

    @Test
    fun `nobody has to wait or pay for an automatic update`() {
        github.publish("2026.12.12", "new")
        fun assertNotUpdated() {
            updateIfDue()
            assertEquals("2026.11.01", installed.version.value)
        }

        network.value = OFFLINE
        assertNotUpdated()
        network.value = MOBILE_DATA
        assertNotUpdated()
        network.value = WIFI
        isBusy = true
        assertNotUpdated()
        isBusy = false
        settings[Updates.Automatic] = false
        assertNotUpdated()

        settings[Updates.Automatic] = true
        network.value = MOBILE_DATA
        settings[Connection.MobileData] = true
        updateIfDue()
        assertEquals("2026.12.12", installed.version.value)
    }

    @Test
    fun `nobody hears of an automatic update that fails, and the next one is a day later`() {
        github.publish("2026.12.12", "new")
        starts = { false }
        updateIfDue()
        assertEquals(State.Idle, updates.state.value)
        assertEquals("2026.11.01", installed.version.value)

        starts = { true }
        now += 1.days.inWholeMilliseconds - 1
        updateIfDue()
        assertEquals("2026.11.01", installed.version.value)

        now += 1
        updateIfDue()
        assertEquals("2026.12.12", installed.version.value)
    }

    @Test
    fun `a program that nobody has installed stays away`() {
        var installs = 0
        val component = MutableStateFlow<String?>(null)
        val updates =
            updatesOf(Tool.GalleryDl, component) {
                component.value = "1.${++installs}"
                true
            }
        fun updateIfDue() = runBlocking { withTimeout(20.seconds) { updates.updateIfDue() } }

        updateIfDue()
        assertEquals(null, component.value)

        runBlocking { assertEquals(null, updates.update()) }
        assertEquals("1.1", component.value)
        now += 30.days.inWholeMilliseconds
        updateIfDue()
        assertEquals("1.2", component.value)
    }

    @Test
    fun `the two programs have nothing to do with each other`() {
        github.publish("2026.12.12", "new")
        val other = updatesOf(Tool.GalleryDl, MutableStateFlow("1.0")) { true }

        start()

        assertEquals(State.Idle, other.state.value)
        assertEquals(0L, settings[Memory.lastUpdate(Tool.GalleryDl)])
        assertEquals(0L, settings[Memory.lastTry(Tool.GalleryDl)])
    }

    @Test
    fun `an installation goes on when nobody waits for it any more`() = runBlocking {
        val installation = CompletableDeferred<Boolean>()
        var installs = 0
        val updates =
            updatesOf(Tool.GalleryDl, MutableStateFlow(null)) {
                installs++
                installation.await()
            }
        val first = async { updates.update() }
        val second = async { updates.update() }
        withTimeout(20.seconds) { updates.state.first { it == State.Running } }

        first.cancelAndJoin()
        installation.complete(true)

        assertEquals(null, withTimeout(20.seconds) { second.await() })
        assertEquals(1, installs)
    }

    private val notLoaded =
        ProcessOutput(
            1,
            stderr = "CANNOT LINK EXECUTABLE \"/libpython.so\": library \"libz.so\" not found",
        )

    @Test
    fun `whoever taps again after Python did not start gets a real second try`() {
        var problem = IOException("unexpected end of stream")
        updates = updatesOf(Tool.GalleryDl, MutableStateFlow(null)) { throw problem }
        start()
        problem = DoesNotStartException("Python", notLoaded)
        start()
        assertFalse("The connection was bad before", mayUnpack)

        start()

        assertTrue(mayUnpack)
    }

    @Test
    fun `says in the words of the app why a program was not installed`() = runBlocking {
        val problems =
            mapOf(
                UnknownHostException("pypi.org") to ErrorCategory.Network,
                RefusedException("pypi.org", 503) to ErrorCategory.Network,
                DamagedException("wrong checksum") to ErrorCategory.Unknown,
                IOException("write failed: ENOSPC (No space left on device)") to
                    ErrorCategory.StorageFull,
                DoesNotStartException("gallery-dl 1.32.23", null) to ErrorCategory.DoesNotStart,
                DoesNotStartException("Python", notLoaded) to ErrorCategory.PythonDoesNotStart,
                NotUnpackedException(IOException("Not a ZIP file"), wasWanted = true) to
                    ErrorCategory.PythonStillDoesNotStart,
            )
        for ((exception, category) in problems) {
            val updates = updatesOf(Tool.GalleryDl, MutableStateFlow(null)) { throw exception }

            val error = withTimeout(20.seconds) { updates.update() }!!

            assertEquals("$exception", category, error.category)
            assertEquals(TaskError.Step.Install, error.step)
            assertEquals(Tool.GalleryDl, error.tool)
        }
    }
}
