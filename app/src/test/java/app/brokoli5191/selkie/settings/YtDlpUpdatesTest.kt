package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.engine.EngineSetup
import app.brokoli5191.selkie.engine.FakeGitHub
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.YtDlpReleases
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.service.video
import app.brokoli5191.selkie.settings.YtDlpUpdates.State
import app.brokoli5191.selkie.ui.fakeSettings
import java.io.File
import kotlin.time.Duration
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
import org.junit.Assert.assertTrue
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

    private val now = 1_800_000_000_000
    private val settings = fakeSettings()
    private val network = MutableStateFlow(NetworkState(isConnected = true))
    private val queue = TestQueue()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val installed by lazy { InstalledYtDlp(File(folder.root, "engine/yt-dlp")) }

    /** What the check whether the new file starts does. */
    private var starts: suspend () -> Boolean = { true }
    private lateinit var updates: YtDlpUpdates

    @Before
    fun setUp() {
        installed.replace(folder.newFile(), "2026.11.01")
        github.publish("2026.12.12", "stable")
        github.publish("2026.12.20.232717", "nightly", YtDlpChannel.Nightly)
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
                setup = EngineSetup {},
                downloader = queue.downloader,
                networks = network,
                now = { now },
            )
    }

    @After
    fun close() {
        scope.cancel()
        queue.close()
    }

    private fun lastUpdateWas(ago: Duration) {
        settings[Memory.YtDlpUpdate] = now - ago.inWholeMilliseconds
    }

    private fun updateIfDue() = runBlocking {
        withTimeout(20.seconds) { updates.updateIfDue() }
    }

    private fun awaitState(condition: (State) -> Boolean): State = runBlocking {
        withTimeout(20.seconds) { updates.state.first(condition) }
    }

    private fun assertIsNew() = assertEquals("2026.12.20.232717", installed.version.value)

    private fun assertIsOld() {
        assertEquals("2026.11.01", installed.version.value)
        assertEquals("Nobody was asked", emptyList<String>(), github.fetched)
    }

    @Test
    fun `updates when the time has come, and not again right after that`() {
        updateIfDue()
        assertIsNew()
        assertEquals(now, settings[Memory.YtDlpUpdate])

        github.fetched.clear()
        updateIfDue()
        assertEquals(emptyList<String>(), github.fetched)
    }

    @Test
    fun `waits as long as the user wants`() {
        for ((interval, tooEarly) in
            listOf(
                UpdateInterval.Day to 23.hours,
                UpdateInterval.Week to 6.days,
                UpdateInterval.Month to 29.days,
            )) {
            settings[Updates.Interval] = interval
            lastUpdateWas(ago = tooEarly)
            updateIfDue()
            assertIsOld()
        }

        lastUpdateWas(ago = 31.days)
        updateIfDue()
        assertIsNew()
    }

    @Test
    fun `leaves yt-dlp alone if the user does not want updates`() {
        settings[Updates.YtDlp] = false

        updateIfDue()

        assertIsOld()
    }

    @Test
    fun `an update needs the same network as a download`() {
        network.value = NetworkState(isConnected = false)
        updateIfDue()
        assertIsOld()

        network.value = NetworkState(isConnected = true, isMetered = true)
        updateIfDue()
        assertIsOld()

        settings[Connection.MobileData] = true
        updateIfDue()
        assertIsNew()
    }

    @Test
    fun `an update does not make a download wait`() {
        val task = queue.add(video("a"))
        updateIfDue()
        assertIsOld()

        queue.complete(task)
        updateIfDue()
        assertIsNew()
    }

    @Test
    fun `tries again at the next start if an update has failed`() {
        starts = { false }
        updateIfDue()
        assertEquals("2026.11.01", installed.version.value)

        starts = { true }
        updateIfDue()
        assertIsNew()
    }

    @Test
    fun `takes the releases that the user wants`() {
        settings[Updates.Channel] = YtDlpChannel.Stable

        updateIfDue()

        assertEquals("2026.12.12", installed.version.value)
    }

    @Test
    fun `a second tap does not start a second update`() {
        val check = CompletableDeferred<Boolean>()
        starts = { check.await() }

        updates.start()
        assertEquals(State.Running, updates.state.value)
        updates.start()
        check.complete(true)

        assertEquals(State.Updated, awaitState { it != State.Running })
        assertEquals(2, github.fetched.size) // The checksum and the file.
        assertIsNew()
    }

    @Test
    fun `says when there is nothing newer`() {
        updates.start()
        assertEquals(State.Updated, awaitState { it != State.Running })

        updates.start()

        assertEquals(State.UpToDate, awaitState { it != State.Running })
    }

    @Test
    fun `says when an update has failed, and it can be started again`() {
        starts = { false }
        updates.start()
        assertTrue(awaitState { it != State.Running } is State.Failed)
        assertEquals("2026.11.01", installed.version.value)

        starts = { true }
        updates.start()
        assertEquals(State.Updated, awaitState { it is State.Updated })
    }
}
