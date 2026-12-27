package app.brokoli5191.selkie.engine

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class YtDlpUpdaterTest {
    @get:Rule val github = FakeGitHub()
    @get:Rule val folder = TemporaryFolder()

    private val http = OkHttpClient()
    private val gate = YtDlpGate()
    private lateinit var file: File
    private lateinit var downloads: File
    private lateinit var installed: InstalledYtDlp
    private lateinit var updater: YtDlpUpdater

    /** What the check whether the new file starts does. */
    private var starts: suspend (File) -> Boolean = { true }

    @Before
    fun setUp() {
        file = File(folder.root, "engine/yt-dlp")
        downloads = File(folder.root, "downloads")
        installed = InstalledYtDlp(file)
        install("old", "2026.11.01")
        updater = updater()
    }

    private fun updater(maxHold: Duration = 1.minutes) =
        YtDlpUpdater(
            http = http,
            releases = YtDlpReleases(http, github.project),
            installed = installed,
            gate = gate,
            folder = downloads,
            maxHold = maxHold,
            tryOut = { ProcessOutput(if (starts(it)) 0 else 1) },
        )

    private fun install(content: String, version: String) =
        installed.replace(folder.newFile().apply { writeText(content) }, version)

    private fun update(channel: YtDlpChannel = YtDlpChannel.Stable) = test {
        updater.update(channel)
    }

    private fun <T> test(block: suspend CoroutineScope.() -> T): T = runBlocking {
        withTimeout(20.seconds, block)
    }

    private fun assertInUse(content: String, version: String) {
        assertEquals(content, file.readText())
        assertEquals(version, installed.version.value)
        assertEquals(version, InstalledYtDlp(file).version.value)
    }

    private fun assertNothingLeft() {
        assertEquals(emptyList<File>(), downloads.listFiles().orEmpty().toList())
        assertFalse(updater.updating.value)
    }

    /** The update fails, the old file goes on, and the next attempt is not disturbed. */
    private fun assertFailsAndRecovers(repair: () -> Unit) {
        assertThrows(IOException::class.java) { update() }
        assertInUse("old", "2026.11.01")
        assertNothingLeft()

        repair()
        assertTrue(update())
        assertInUse("new", "2026.12.12")
    }

    @Test
    fun `installs a newer version and cleans up`() {
        github.publish("2026.12.12", "new")

        assertTrue(update())

        assertInUse("new", "2026.12.12")
        assertNothingLeft()
    }

    @Test
    fun `does not download the version in use again`() {
        github.publish("2026.11.01", "old")

        assertFalse(update())

        assertEquals(listOf("yt-dlp/2026.11.01/SHA2-256SUMS"), github.fetched)
        assertInUse("old", "2026.11.01")
        assertNothingLeft()
    }

    @Test
    fun `switching from nightly to stable goes back to the older release`() {
        install("nightly", "2026.12.20.232717")
        github.publish("2026.12.12", "stable")

        assertTrue(update())

        assertInUse("stable", "2026.12.12")
    }

    @Test
    fun `the next start of the app does not undo an update`() {
        // The app came with a release that is newer than the last nightly build.
        install("bundled", "2026.12.12")
        github.publish("2026.12.10.232717", "nightly", YtDlpChannel.Nightly)

        update(YtDlpChannel.Nightly)
        val afterUpdate = installed.version.value
        installed.replaceIfOlder("2026.12.12") { "bundled".byteInputStream() }

        assertEquals(afterUpdate, installed.version.value)
    }

    @Test
    fun `without network the old version stays`() {
        github.publish("2026.12.12", "new")
        github.goOffline()

        assertThrows(IOException::class.java) { update() }

        assertInUse("old", "2026.11.01")
        assertNothingLeft()
    }

    @Test
    fun `a wrong checksum keeps the old version`() {
        val wrong = FakeGitHub.sha256("something else")
        github.publish("2026.12.12", "new", checksums = "$wrong  yt-dlp\n")

        assertFailsAndRecovers { github.publish("2026.12.12", "new") }
    }

    @Test
    fun `a connection that breaks off keeps the old version`() {
        github.publish("2026.12.12", "new")
        github.intercept = { file ->
            MockResponse()
                .setBody("n".repeat(100_000))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
                .takeIf { file.endsWith("/yt-dlp") }
        }

        assertFailsAndRecovers { github.intercept = { null } }
    }

    @Test
    fun `a version that does not start keeps the old one`() {
        github.publish("2026.12.12", "new")
        starts = { false }

        assertFailsAndRecovers { starts = { true } }
    }

    @Test
    fun `a check that cannot even run keeps the old version`() {
        github.publish("2026.12.12", "new")
        starts = { throw IOException("Cannot run program") }

        assertFailsAndRecovers { starts = { true } }
    }

    @Test
    fun `checks the complete new file while the old one is still in use`() {
        github.publish("2026.12.12", "new")
        val seen = mutableListOf<String>()
        starts = { candidate ->
            seen += candidate.readText()
            seen += file.readText()
            true
        }

        update()

        assertEquals(listOf("new", "old"), seen)
    }

    @Test
    fun `new tasks are held back while an update runs`() {
        github.publish("2026.12.12", "new")
        var held = false
        starts = {
            held = updater.holdsTasks.value
            true
        }

        update()

        assertTrue(held)
        assertFalse(updater.holdsTasks.value)
    }

    // A recording can run for hours, and the rest of the queue need not wait for it.
    @Test
    fun `new tasks are not held back for ever`() = test {
        github.publish("2026.12.12", "new")
        updater = updater(maxHold = 50.milliseconds)
        val recording = CompletableDeferred<Unit>()
        val process = launch(start = CoroutineStart.UNDISPATCHED) { gate.use { recording.await() } }

        val update = async { updater.update(YtDlpChannel.Stable) }
        updater.holdsTasks.first { it }
        updater.holdsTasks.first { !it }

        assertTrue(update.isActive)
        assertTrue(updater.updating.value)
        recording.complete(Unit)
        assertTrue(update.await())
        process.join()
        assertInUse("new", "2026.12.12")
    }

    // There are days without a nightly build.
    @Test
    fun `a nightly build that is older than the release is not installed`() {
        install("stable", "2026.12.12")
        github.publish("2026.12.10.232717", "nightly", YtDlpChannel.Nightly)

        assertFalse(update(YtDlpChannel.Nightly))

        assertInUse("stable", "2026.12.12")
    }

    @Test
    fun `waits for a running process before it swaps the files`() = test {
        github.publish("2026.12.12", "new")
        val checked = CompletableDeferred<Unit>()
        starts = { checked.complete(Unit) }
        val download = CompletableDeferred<Unit>()
        val process =
            launch(start = CoroutineStart.UNDISPATCHED) {
                gate.use {
                    download.await()
                    assertEquals("old", file.readText())
                }
            }

        val update = async { updater.update(YtDlpChannel.Stable) }
        checked.await()
        // Everything is done but the swap. Gives the updater many chances to do it too early.
        repeat(100) { yield() }

        assertTrue(update.isActive)
        assertTrue(updater.updating.value)
        assertInUse("old", "2026.11.01")

        download.complete(Unit)
        assertTrue(update.await())
        process.join()
        assertInUse("new", "2026.12.12")
    }

    @Test
    fun `no process sees the file change while it runs`() = test {
        github.publish("2026.12.12", "new")
        val processes =
            List(4) {
                async(Dispatchers.Default) {
                    List(500) {
                        gate.use {
                            val atStart = file.readText()
                            yield()
                            atStart to file.readText()
                        }
                    }
                }
            }

        updater.update(YtDlpChannel.Stable)

        val seen = processes.awaitAll().flatten()
        assertTrue(seen.all { (atStart, atEnd) -> atStart == atEnd })
        assertInUse("new", "2026.12.12")
    }

    @Test
    fun `two callers at once cause one update`() = test {
        github.publish("2026.12.12", "new")
        val checks = mutableListOf<File>()
        starts = { checks.add(it) }

        val results = List(2) { async { updater.update(YtDlpChannel.Stable) } }.awaitAll()

        assertEquals(listOf(true, false), results)
        assertEquals(1, checks.size)
        assertEquals(1, github.fetched.count { it.endsWith("/yt-dlp") })
        assertInUse("new", "2026.12.12")
    }

    @Test
    fun `the second caller takes over when the first one fails`() = test {
        github.publish("2026.12.12", "new")
        val answers = ArrayDeque(listOf(false, true))
        starts = { answers.removeFirst() }

        val first = async { runCatching { updater.update(YtDlpChannel.Stable) } }
        val second = async { updater.update(YtDlpChannel.Stable) }

        assertTrue(first.await().isFailure)
        assertTrue(second.await())
        assertInUse("new", "2026.12.12")
    }

    @Test
    fun `canceling in the middle of the download leaves no trace`() = test {
        github.publish("2026.12.12", "new")
        github.intercept = { file ->
            MockResponse()
                .setBody("n".repeat(1_000_000))
                .throttleBody(1_000, 20, TimeUnit.MILLISECONDS)
                .takeIf { file.endsWith("/yt-dlp") }
        }
        val update = launch { updater.update(YtDlpChannel.Stable) }
        while (downloads.listFiles().orEmpty().none { it.length() > 0 }) delay(5)

        update.cancelAndJoin()

        assertInUse("old", "2026.11.01")
        assertNothingLeft()

        github.intercept = { null }
        assertTrue(updater.update(YtDlpChannel.Stable))
        assertInUse("new", "2026.12.12")
    }

    @Test
    fun `canceling while a process is running leaves no trace`() = test {
        github.publish("2026.12.12", "new")
        val checked = CompletableDeferred<Unit>()
        starts = { checked.complete(Unit) }
        val download = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { gate.use { download.await() } }
        val update = launch { updater.update(YtDlpChannel.Stable) }
        checked.await()
        repeat(100) { yield() }

        update.cancelAndJoin()
        assertNothingLeft()

        download.complete(Unit)
        gate.replace {}
        assertInUse("old", "2026.11.01")
    }

    @Test
    fun `starts over after the app was killed during the download`() {
        github.publish("2026.12.12", "new")
        downloads.mkdirs()
        File(downloads, "yt-dlp-2026.12.12").writeText("a complete but unchecked file")
        File(downloads, "yt-dlp-2026.12.12.part").writeText("more than the new file will have")

        assertTrue(update())

        assertInUse("new", "2026.12.12")
        assertNothingLeft()
    }

    @Test
    fun `repairs the version if the app was killed right after the swap`() {
        github.publish("2026.12.12", "new")
        file.writeText("new")

        assertTrue(update())

        assertInUse("new", "2026.12.12")
    }
}
