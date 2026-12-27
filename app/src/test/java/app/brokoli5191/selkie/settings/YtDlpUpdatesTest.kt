package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.download.MOBILE_DATA
import app.brokoli5191.selkie.download.OFFLINE
import app.brokoli5191.selkie.download.WIFI
import app.brokoli5191.selkie.engine.FakeGitHub
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.YtDlpReleases
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.settings.YtDlpUpdates.State
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.update.UpdateProblem
import java.io.File
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class YtDlpUpdatesTest {
    @get:Rule val github = FakeGitHub()
    @get:Rule val folder = TemporaryFolder()

    private val settings = fakeSettings()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val network = MutableStateFlow(WIFI)
    private var isBusy = false
    private var now = 1_800_000_000_000
    /** The check whether a new version runs on this phone. */
    private var starts: suspend () -> Boolean = { true }
    private lateinit var installed: InstalledYtDlp
    private lateinit var updates: YtDlpUpdates

    @Before
    fun setUp() {
        installed = InstalledYtDlp(File(folder.root, "engine/yt-dlp"))
        installed.replace(folder.newFile(), "2026.11.01")
        settings[Updates.Channel] = YtDlpChannel.Stable
        val http = OkHttpClient()
        updates =
            YtDlpUpdates(
                scope = scope,
                settings = settings,
                updater =
                    YtDlpUpdater(
                        http = http,
                        releases = YtDlpReleases(http, github.project),
                        installed = installed,
                        gate = YtDlpGate(),
                        folder = File(folder.root, "downloads"),
                        starts = { starts() },
                    ),
                installed = installed,
                prepare = {},
                isBusy = { isBusy },
                networks = network,
                now = { now },
            )
    }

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
        assertEquals(now, settings[Memory.YtDlpUpdate])
        assertEquals(State.UpToDate, start())
    }

    @Test
    fun `says why an update did not work`() {
        github.publish("2026.12.12", "new")
        starts = { false }
        assertEquals(State.Failed(UpdateProblem.DoesNotStart), start())

        github.goOffline()
        assertEquals(State.Failed(UpdateProblem.Offline), start())
        assertEquals("2026.11.01", installed.version.value)
        assertEquals(0L, settings[Memory.YtDlpUpdate])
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
            settings[Memory.YtDlpUpdate] = now - age.inWholeMilliseconds
            updateIfDue()
            assertEquals("$interval", "2026.11.01", installed.version.value)
        }

        settings[Memory.YtDlpUpdate] = now - 31.days.inWholeMilliseconds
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
        settings[Updates.YtDlp] = false
        assertNotUpdated()

        settings[Updates.YtDlp] = true
        network.value = MOBILE_DATA
        settings[Connection.MobileData] = true
        updateIfDue()
        assertEquals("2026.12.12", installed.version.value)
    }

    @Test
    fun `nobody hears of an automatic update that fails, and the next one comes soon`() {
        github.publish("2026.12.12", "new")
        starts = { false }
        updateIfDue()
        assertEquals(State.Idle, updates.state.value)
        assertEquals("2026.11.01", installed.version.value)

        starts = { true }
        updateIfDue()
        assertEquals("2026.12.12", installed.version.value)
    }
}
