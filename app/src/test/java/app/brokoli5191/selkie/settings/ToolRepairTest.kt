package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.download.ToolRepair.Result
import app.brokoli5191.selkie.engine.FakeGitHub
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.YtDlpReleases
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.ui.fakeSettings
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When a yt-dlp that does not understand a website is replaced without asking. */
@RunWith(RobolectricTestRunner::class)
class ToolRepairTest {
    @get:Rule val github = FakeGitHub()
    @get:Rule val folder = TemporaryFolder()

    private val settings = fakeSettings()
    private val network = MutableStateFlow(NetworkState(isConnected = true))
    private var now = 1_800_000_000_000
    private val announcements = AtomicInteger()

    private var prepare: suspend () -> Unit = {}
    private lateinit var installed: InstalledYtDlp

    @Before
    fun setUp() {
        installed = InstalledYtDlp(File(folder.root, "engine/yt-dlp"))
        install(OLD)
        publish(NEW)
    }

    private fun install(version: String) =
        installed.replace(folder.newFile().apply { writeText(version) }, version)

    private fun publish(version: String) =
        github.publish(version, "content of $version", YtDlpChannel.Nightly)

    private fun <T> test(block: suspend CoroutineScope.(ToolUpdates) -> T): T = runBlocking {
        withTimeout(20.seconds) {
            val http = OkHttpClient()
            val updater =
                YtDlpUpdater(
                    http = http,
                    releases = YtDlpReleases(http, github.project),
                    installed = installed,
                    gate = YtDlpGate(),
                    folder = File(folder.root, "downloads"),
                    tryOut = { ProcessOutput(0) },
                )
            block(
                ToolUpdates(
                    tool = Tool.YtDlp,
                    scope = this,
                    settings = settings,
                    installed = installed.version,
                    prepare = { prepare() },
                    installNewest = { updater.update(settings[Updates.Channel]) },
                    isBusy = { false },
                    networks = network,
                    now = { now },
                ),
            )
        }
    }

    private fun repair(failedVersion: String = OLD): Result = test {
        it.repair(failedVersion, announcements::incrementAndGet)
    }

    @Test
    fun `gets the newest version`() {
        assertEquals(Result.Repaired, repair())

        assertEquals(NEW, installed.version.value)
        assertEquals(1, announcements.get())
    }

    @Test
    fun `says so if it has the newest version already`() {
        publish(OLD)

        assertEquals(Result.NothingNewer, repair())
    }

    @Test
    fun `the version to note is the one that came with an update of the app`() {
        prepare = { install(NEW) }

        val version = test { it.version() }

        assertEquals(NEW, version)
        assertEquals(Result.NothingNewer, repair(version))
    }

    @Test
    fun `whoever runs a program that is not ready finds out by himself`() {
        prepare = { throw IOException("no space left") }

        assertEquals(OLD, test { it.version() })
    }

    @Test
    fun `an update that has just happened is good enough`() {
        settings[Memory.lastUpdate(Tool.YtDlp)] = now

        assertEquals(Result.Repaired, repair(failedVersion = "2026.10.01.000000"))
        assertEquals(OLD, installed.version.value)
        assertEquals(0, announcements.get())
    }

    @Test
    fun `tries it once a day at most`() {
        assertEquals(Result.Repaired, repair())
        publish(NEWER)

        now += 24.hours.inWholeMilliseconds - 1
        assertEquals(Result.NotUpdated, repair(failedVersion = NEW))
        assertEquals(NEW, installed.version.value)

        now += 1
        assertEquals(Result.Repaired, repair(failedVersion = NEW))
        assertEquals(NEWER, installed.version.value)
    }

    @Test
    fun `an update by the user counts as well`() {
        publish(OLD)
        test { assertNull(it.update()) }
        publish(NEW)
        now += 1.hours.inWholeMilliseconds

        assertEquals(Result.NotUpdated, repair())
    }

    @Test
    fun `an attempt without success counts as well`() {
        prepare = { throw IOException("no space left") }
        assertEquals(Result.NotUpdated, repair())
        prepare = {}

        now += 1.hours.inWholeMilliseconds
        assertEquals(Result.NotUpdated, repair())
        assertEquals(1, announcements.get())
        assertEquals(OLD, installed.version.value)
    }

    // Android may stop the app in the middle of one as soon as nothing is downloaded any more.
    @Test
    fun `a regular update without success does not count`() {
        prepare = { throw IOException("connection reset") }
        test { it.updateIfDue() }
        assertEquals(now, settings[Memory.lastTry(Tool.YtDlp)])
        prepare = {}

        assertEquals(Result.Repaired, repair())
    }

    @Test
    fun `a clock that was wrong does not matter for long`() {
        settings[Memory.lastUpdate(Tool.YtDlp)] = now + 1000.hours.inWholeMilliseconds
        settings[Memory.lastRepair(Tool.YtDlp)] = now + 1000.hours.inWholeMilliseconds

        assertEquals(Result.Repaired, repair())
    }

    @Test
    fun `does nothing if it is turned off`() {
        settings[Updates.SelfHealing] = false

        assertEquals(Result.NotUpdated, repair())
        assertEquals(OLD, installed.version.value)
    }

    @Test
    fun `turning off the regular updates does not turn off the repair`() {
        settings[Updates.Automatic] = false

        assertEquals(Result.Repaired, repair())
    }

    @Test
    fun `respects the setting for mobile data`() {
        network.value = NetworkState(isConnected = true, isMetered = true)
        settings[Connection.MobileData] = false
        assertEquals(Result.NotUpdated, repair())
        assertEquals(0, announcements.get())

        settings[Connection.MobileData] = true
        assertEquals(Result.Repaired, repair())
    }

    @Test
    fun `does not count an attempt that was not allowed`() {
        network.value = NetworkState.Offline
        assertEquals(Result.NotUpdated, repair())

        network.value = NetworkState(isConnected = true)
        assertEquals(Result.Repaired, repair())
    }

    @Test
    fun `downloads that fail at the same time wait for the same update`() {
        val gate = CompletableDeferred<Unit>()
        prepare = { gate.await() }

        val results = test { updates ->
            val repairs =
                List(3) {
                    async {
                        updates.repair(OLD) {
                            if (announcements.incrementAndGet() == 3) gate.complete(Unit)
                        }
                    }
                }
            repairs.awaitAll()
        }

        assertEquals(List(3) { Result.Repaired }, results)
        assertEquals(
            listOf("yt-dlp"),
            github.fetched.map { it.substringAfterLast('/') }.filter { it == "yt-dlp" },
        )
    }

    @Test
    fun `the user can update at any time`() {
        settings[Memory.lastRepair(Tool.YtDlp)] = now - 1.minutes.inWholeMilliseconds
        settings[Updates.SelfHealing] = false

        test { assertNull(it.update()) }

        assertEquals(NEW, installed.version.value)
    }

    @Test
    fun `an update that is not possible is no reason to crash`() {
        github.goOffline()

        val error = test { it.update() }
        assertEquals(ErrorCategory.Network, error?.category)

        assertEquals(OLD, installed.version.value)
    }

    private companion object {
        const val OLD = "2026.11.01.000000"
        const val NEW = "2026.12.12.000000"
        const val NEWER = "2026.12.20.000000"
    }
}
