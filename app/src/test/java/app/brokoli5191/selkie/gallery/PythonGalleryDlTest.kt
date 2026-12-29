package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.engine.DoesNotStartException
import app.brokoli5191.selkie.engine.EngineSetup
import app.brokoli5191.selkie.engine.FakeProcessRunner
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.GalleryDlErrors
import app.brokoli5191.selkie.errors.PythonErrors
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PythonGalleryDlTest {
    @get:Rule val folder = TemporaryFolder()

    private val runtime =
        PythonRuntime(File("/native"), File("/packages"), File("/engine/yt-dlp"), File("/tmp"))
    private val gate = YtDlpGate()
    private val processes = FakeProcessRunner { command, onLine -> answer(command, onLine) }
    private var answer: suspend (List<String>, (String) -> Boolean) -> ProcessOutput = { _, _ ->
        ProcessOutput(0)
    }
    private var prepare: suspend () -> Unit = {}
    private var repair: suspend () -> Unit = {}

    private val setup = EngineSetup(unpackAgain = { repair() }) { prepare() }

    private val notLoaded =
        ProcessOutput(
            1,
            stderr =
                "CANNOT LINK EXECUTABLE \"/native/libpython.so\": library " +
                    "\"libpython3.12.so.1.0\" not found: needed by main executable",
        )

    private lateinit var installed: InstalledGalleryDl
    private lateinit var packages: File
    private lateinit var galleryDl: PythonGalleryDl

    @Before
    fun setUp() = runBlocking {
        installed = InstalledGalleryDl(folder.root)
        installed.replace(listOf(InstalledPackage("gallery-dl", "1.32.23", ""))) { packages = it }
        galleryDl = PythonGalleryDl(processes, runtime, installed, gate, setup)
    }

    @Test
    fun `runs as a program of its own with the Python of the app`() = runTest {
        galleryDl.run(listOf("--resolve-json", "--", "https://example.invalid"))

        assertEquals(
            listOf("/native/libpython.so", "-m", "gallery_dl") +
                listOf("--resolve-json", "--", "https://example.invalid"),
            processes.commands.single(),
        )
        val environment = processes.environments.single()
        assertEquals("$packages:/engine/yt-dlp", environment["PYTHONPATH"])
        runtime.environment.forEach { (name, value) -> assertEquals(value, environment[name]) }
    }

    @Test
    fun `gallery-dl has a home of its own to write to`() = runTest {
        assertFalse(installed.home.exists())

        galleryDl.run(emptyList())

        assertTrue(installed.home.isDirectory)
    }

    @Test
    fun `without an installation nothing is started`() = runTest {
        installed.remove()

        assertThrows(GalleryDlMissingException::class.java) {
            runBlocking { galleryDl.run(emptyList()) }
        }
        assertTrue(processes.commands.isEmpty())
    }

    @Test
    fun `Python and its files are there before anything runs`() = runTest {
        val ready = CompletableDeferred<Unit>()
        prepare = { ready.await() }
        val run = launch { galleryDl.run(emptyList()) }
        runCurrent()
        assertTrue(processes.commands.isEmpty())

        ready.complete(Unit)
        run.join()
        assertEquals(1, processes.commands.size)
    }

    @Test
    fun `starts once more after a repair if Android cannot load Python`() = runTest {
        var isDamaged = true
        answer = { _, _ -> if (isDamaged) notLoaded else ProcessOutput(0, "1.32.23") }
        repair = { isDamaged = false }

        assertEquals("1.32.23", galleryDl.run(listOf("--version")).stdout)

        assertEquals(2, processes.commands.size)
        assertEquals("The same command", 1, processes.commands.distinct().size)
    }

    @Test
    fun `says so if somebody has tried it again and it was no use`() = runTest {
        answer = { _, _ -> notLoaded }
        galleryDl.run(emptyList())
        setup.allowUnpacking()

        val lines = mutableListOf<String>()
        val output = galleryDl.run(emptyList()) { lines.add(it) }

        assertEquals("It stands in the log", listOf(PythonErrors.STILL_NOT_LOADED), lines)
        assertEquals(
            ErrorCategory.PythonStillDoesNotStart,
            GalleryDlErrors.categoryOf(output.stderr, output.exitCode),
        )
    }

    @Test
    fun `its installation repairs Python as well`() = runTest {
        var isDamaged = true
        answer = { _, _ -> if (isDamaged) notLoaded else ProcessOutput(0, "Python 3.12.11") }
        repair = { isDamaged = false }

        assertEquals("3.12.11", galleryDl.version().toString())

        isDamaged = true
        setup.allowUnpacking()
        assertTrue(galleryDl.tryOut(File("/new")).succeeded)
    }

    @Test
    fun `yt-dlp is not replaced while gallery-dl can read from it`() = runTest {
        val end = CompletableDeferred<Unit>()
        answer = { _, _ ->
            end.await()
            ProcessOutput(0)
        }
        val run = launch { galleryDl.run(emptyList()) }
        runCurrent()
        var isReplaced = false
        val update = launch { gate.replace { isReplaced = true } }
        runCurrent()
        assertFalse(isReplaced)

        end.complete(Unit)
        run.join()
        update.join()
        assertTrue(isReplaced)
    }

    @Test
    fun `is stopped if it says nothing any more, and its last words count`() = runTest {
        var isStopped = false
        answer = { _, onLine ->
            delay(80.seconds)
            onLine("[site][warning] first")
            delay(80.seconds)
            onLine("[site][warning] second")
            try {
                awaitCancellation()
            } finally {
                isStopped = true
            }
        }

        val output = galleryDl.run(emptyList())

        assertTrue(isStopped)
        assertEquals(GalleryDlErrors.STALLED, output.exitCode)
        assertEquals(
            listOf(
                "[site][warning] first",
                "[site][warning] second",
                "[selkie][info] gallery-dl has said nothing for 90 seconds, so Selkie has stopped it",
            ),
            output.stderr.lines(),
        )
        assertEquals((80 + 80 + 90) * 1000L, currentTime)
    }

    @Test
    fun `progress is a sign of life although nobody keeps it`() = runTest {
        answer = { _, onLine ->
            repeat(100) {
                delay(1.minutes)
                onLine("progress")
            }
            ProcessOutput(0, stdout = "done")
        }

        val output = galleryDl.run(emptyList()) { false }

        assertEquals(ProcessOutput(0, stdout = "done"), output)
    }

    @Test
    fun `is stopped after the limit even if it says something all the time`() = runTest {
        answer = { _, onLine ->
            while (true) {
                delay(20.seconds)
                onLine("[deviantart][warning] API responded with 429 Too Many Requests.")
            }
            @Suppress("UNREACHABLE_CODE") ProcessOutput(0)
        }

        val lines = mutableListOf<String>()
        val output = galleryDl.run(emptyList(), limit = 2.minutes) { lines.add(it) }

        assertEquals(GalleryDlErrors.STALLED, output.exitCode)
        assertEquals(output.stderr.lines(), lines)
        assertTrue("was not done after 120 seconds" in lines.last())
        assertEquals(ErrorCategory.Network, GalleryDlErrors.categoryOf(lines.last(), 124))
        assertEquals(120_000L, currentTime)
    }

    @Test
    fun `canceling stops it`() = runTest {
        var isStopped = false
        answer = { _, _ ->
            try {
                awaitCancellation()
            } finally {
                isStopped = true
            }
        }
        val run = launch { galleryDl.run(emptyList()) }
        runCurrent()

        run.cancelAndJoin()

        assertTrue(isStopped)
    }

    @Test
    fun `an error while starting reaches the caller`() = runTest {
        answer = { _, _ -> throw IOException("error=13, Permission denied") }

        val result = async { runCatching { galleryDl.run(emptyList()) } }.await()

        assertEquals("error=13, Permission denied", result.exceptionOrNull()?.message)
    }

    @Test
    fun `knows the version of Python`() = runTest {
        answer = { _, _ -> ProcessOutput(0, stdout = "Python 3.12.11\n") }
        assertEquals("3.12.11", galleryDl.version().toString())
        assertEquals(listOf("/native/libpython.so", "--version"), processes.commands.single())

        answer = { _, _ -> notLoaded }
        val error = runCatching { galleryDl.version() }.exceptionOrNull()
        assertTrue(error is DoesNotStartException)
        assertEquals(
            ErrorCategory.PythonDoesNotStart,
            PythonErrors.categoryOf(error?.message.orEmpty()),
        )
    }

    @Test
    fun `checks a new version in its own folder`() = runTest {
        val candidate = File("/new")
        assertTrue(galleryDl.tryOut(candidate).succeeded)
        assertEquals("/new:/engine/yt-dlp", processes.environments.last()["PYTHONPATH"])
        assertEquals("--version", processes.commands.last().last())

        answer = { _, _ -> ProcessOutput(1, stderr = "No module named gallery_dl") }
        assertEquals("No module named gallery_dl", galleryDl.tryOut(candidate).stderr)
    }
}
