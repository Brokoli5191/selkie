package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.PythonErrors
import app.brokoli5191.selkie.errors.YtDlpErrors
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PythonYtDlpTest {
    @get:Rule val compiled = TemporaryFolder()

    private val runtime =
        PythonRuntime(File("/native"), File("/packages"), File("/engine/yt-dlp"), File("/tmp"))
    private val environment by lazy {
        runtime.environment + ("COMPILED_YT_DLP" to compiled.root.path)
    }
    private val gate = YtDlpGate()
    private val processes = FakeProcessRunner { command, _ -> answer(command) }

    private var answer: suspend (command: List<String>) -> ProcessOutput = { ProcessOutput(0) }
    private var prepare: suspend () -> Unit = {}
    private var repair: suspend () -> Unit = {}

    private val setup = EngineSetup(unpackAgain = { repair() }) { prepare() }

    private val ytDlp by lazy {
        PythonYtDlp(
            processes = processes,
            runtime = runtime,
            gate = gate,
            cache = File("/data/cache/yt-dlp"),
            compiled = compiled.root,
            setup = setup,
        )
    }

    private val notLoaded =
        ProcessOutput(
            exitCode = 1,
            stderr =
                "CANNOT LINK EXECUTABLE \"/native/libpython.so\": library " +
                    "\"libandroid-support.so\" not found: needed by main executable",
        )

    /** The value that follows an option on the command line. */
    private fun List<String>.valueOf(option: String): String {
        assertEquals("$option stands there once", 1, count { it == option })
        return this[indexOf(option) + 1]
    }

    @Test
    fun `starts the installed file with Python and the environment for it`() = runTest {
        ytDlp.run(listOf("--dump-json", "https://example.invalid"))

        assertEquals(
            listOf("/native/libpython.so", "/engine/start_yt_dlp.py", "/engine/yt-dlp"),
            processes.commands[0].take(3),
        )
        assertEquals(environment, processes.environments.single())
    }

    @Test
    fun `runs where the caller wants it`() = runTest {
        ytDlp.run(emptyList(), File("/sdcard/Download"))

        assertEquals(listOf(File("/sdcard/Download")), processes.directories)
    }

    @Test
    fun `every request gets the cache folder and the programs that help yt-dlp`() = runTest {
        ytDlp.run(listOf("https://example.invalid/1"))
        ytDlp.run(emptyList())

        assertEquals(2, processes.commands.size)
        processes.commands.forEach { command ->
            assertEquals("/data/cache/yt-dlp", command.valueOf("--cache-dir"))
            assertEquals("quickjs:/native/libqjs.so", command.valueOf("--js-runtimes"))
            assertEquals("/native/libffmpeg.so", command.valueOf("--ffmpeg-location"))
        }
    }

    @Test
    fun `never reads a configuration that another app could have written`() = runTest {
        ytDlp.run(listOf("-P", "/sdcard/Download"))

        assertTrue("--ignore-config" in processes.commands.single())
    }

    @Test
    fun `the arguments of the caller come last and unchanged`() = runTest {
        // What stands later wins, so a custom command can replace what is added here.
        val arguments = listOf("--no-cache-dir", "-o", "%(title)s \"x\".%(ext)s", "--", "-abc")

        ytDlp.run(arguments)

        assertEquals(arguments, processes.commands.single().takeLast(arguments.size))
    }

    @Test
    fun `a new process waits while yt-dlp is being replaced`() = runTest {
        val copied = CompletableDeferred<Unit>()
        launch { gate.replace { copied.await() } }
        runCurrent()

        val run = async { ytDlp.run(emptyList()) }
        runCurrent()
        assertTrue(processes.commands.isEmpty())

        copied.complete(Unit)
        assertTrue(run.await().succeeded)
    }

    @Test
    fun `yt-dlp is not replaced before its process has ended`() = runTest {
        val process = CompletableDeferred<ProcessOutput>()
        answer = { process.await() }
        launch { ytDlp.run(emptyList()) }
        runCurrent()

        var replaced = false
        launch { gate.replace { replaced = true } }
        runCurrent()
        assertFalse(replaced)

        process.complete(ProcessOutput(1))
        runCurrent()
        assertTrue(replaced)
    }

    @Test
    fun `a program that cannot be started does not block updates`() = runTest {
        answer = { throw IOException("Cannot run program") }

        assertTrue(runCatching { ytDlp.run(emptyList()) }.exceptionOrNull() is IOException)

        assertEquals("replaced", gate.replace { "replaced" })
    }

    @Test
    fun `nothing starts before the programs are unpacked`() = runTest {
        val unpacked = CompletableDeferred<Unit>()
        prepare = { unpacked.await() }

        val run = launch { ytDlp.run(emptyList()) }
        runCurrent()
        assertTrue(processes.commands.isEmpty())

        unpacked.complete(Unit)
        run.join()
        assertEquals(1, processes.commands.size)
    }

    @Test
    fun `canceling while the programs are unpacked starts nothing`() = runTest {
        prepare = { CompletableDeferred<Unit>().await() }
        val run = launch { ytDlp.run(emptyList()) }
        runCurrent()

        run.cancelAndJoin()

        assertTrue(processes.commands.isEmpty())
        assertEquals("replaced", gate.replace { "replaced" })
    }

    @Test
    fun `starts once more after a repair if Android cannot load Python`() = runTest {
        var isDamaged = true
        answer = { if (isDamaged) notLoaded else ProcessOutput(0, "2026.12.12") }
        repair = { isDamaged = false }

        assertEquals("2026.12.12", ytDlp.run(listOf("--version")).stdout)

        assertEquals(2, processes.commands.size)
        assertEquals("The same command", 1, processes.commands.distinct().size)
    }

    @Test
    fun `a repair that does not help is no reason to go on trying`() = runTest {
        var repairs = 0
        answer = { notLoaded }
        repair = { repairs++ }

        assertEquals(notLoaded, ytDlp.run(emptyList()))

        assertEquals(notLoaded, ytDlp.run(emptyList()))

        assertEquals(1, repairs)
        assertEquals(4, processes.commands.size)
    }

    @Test
    fun `whoever wants to try again gets a real second try`() = runTest {
        var repairs = 0
        answer = { if (repairs < 2) notLoaded else ProcessOutput(0, "2026.12.12") }
        repair = { repairs++ }
        assertEquals(notLoaded, ytDlp.run(emptyList()))

        setup.allowUnpacking()

        assertEquals("2026.12.12", ytDlp.run(emptyList()).stdout)
        // It has worked, so this is something new and nothing that somebody has read before.
        answer = { notLoaded }
        assertEquals(notLoaded, ytDlp.run(emptyList()))
    }

    @Test
    fun `says so if the second try was no use either`() = runTest {
        answer = { notLoaded }
        setup.allowUnpacking()

        val lines = mutableListOf<String>()
        val output = ytDlp.run(emptyList()) { lines.add(it) }

        assertEquals("${notLoaded.stderr}\n${PythonErrors.STILL_NOT_LOADED}", output.stderr)
        assertEquals("It stands in the log", listOf(PythonErrors.STILL_NOT_LOADED), lines)
        assertEquals(
            ErrorCategory.PythonStillDoesNotStart,
            YtDlpErrors.categoryOf(output.stderr),
        )
    }

    // Otherwise, somebody would read that the new version does not run on this phone.
    @Test
    fun `a new version is not to blame if Python does not start`() = runTest {
        var isDamaged = true
        answer = { if (isDamaged) notLoaded else ProcessOutput(0, "2026.12.12") }
        repair = { isDamaged = false }

        assertTrue(ytDlp.tryOut(File("/cache/candidate")).succeeded)
    }

    @Test
    fun `downloads that fail together also go on together`() = runTest {
        var isDamaged = true
        answer = {
            if (isDamaged) {
                delay(10.milliseconds)
                notLoaded
            } else awaitCancellation()
        }
        repair = {
            if (isDamaged) delay(5.seconds)
            isDamaged = false
        }

        val downloads = List(3) { launch { ytDlp.run(emptyList()) } }
        advanceTimeBy(6.seconds)

        assertEquals("Each of them has started twice", 6, processes.commands.size)
        downloads.forEach { it.cancel() }
    }

    @Test
    fun `the files of Python stay while another process needs them`() = runTest {
        val download = CompletableDeferred<ProcessOutput>()
        var isDamaged = false
        answer = {
            if ("--version" !in it) download.await()
            else if (isDamaged) notLoaded else ProcessOutput(0)
        }
        repair = { isDamaged = false }
        launch { ytDlp.run(listOf("https://example.invalid")) }
        runCurrent()

        isDamaged = true
        val version = async { ytDlp.run(listOf("--version")) }
        runCurrent()
        assertTrue("Nothing is repaired yet", isDamaged)

        download.complete(ProcessOutput(0))
        assertTrue(version.await().succeeded)
    }

    @Test
    fun `only Python itself is worth a repair`() = runTest {
        var repairs = 0
        repair = { repairs++ }
        val others =
            listOf(
                ProcessOutput(0, stderr = notLoaded.stderr),
                ProcessOutput(1, stderr = "ERROR: [youtube] abc: Video unavailable"),
                // Python runs, and it has done something already.
                ProcessOutput(
                    1,
                    stderr =
                        notLoaded.stderr.replace("libpython", "libaria2c") +
                            "\n\nERROR: aria2c exited with code 1",
                ),
            )

        for (output in others) {
            answer = { output }
            assertEquals(output, ytDlp.run(emptyList()))
        }

        assertEquals(0, repairs)
        assertEquals(others.size, processes.commands.size)
    }

    // Otherwise, the first link after an update of the app would have to wait for it.
    @Test
    fun `is compiled before somebody needs it, but not at every start of the app`() = runTest {
        ytDlp.compile()
        assertEquals("yt-dlp", File(processes.commands.single()[2]).name)
        assertEquals("--version", processes.commands.single().last())
        assertEquals(environment, processes.environments.single())

        compiled.newFolder("cb0d0d0a-3080686-1")
        ytDlp.compile()
        assertEquals(1, processes.commands.size)
    }

    @Test
    fun `nothing is repaired while nobody needs yt-dlp`() = runTest {
        answer = { notLoaded }
        repair = { error("This unpacks 130 MB") }

        ytDlp.compile()

        assertEquals(1, processes.commands.size)
    }

    @Test
    fun `a yt-dlp that hangs while it is compiled does not hold back updates`() = runTest {
        answer = { awaitCancellation() }

        ytDlp.compile()

        assertEquals("replaced", gate.replace { "replaced" })
    }

    @Test
    fun `another file can be checked while a download is running`() = runTest {
        answer = { command ->
            if ("--version" in command) ProcessOutput(0, "2026.12.12")
            else CompletableDeferred<ProcessOutput>().await()
        }
        val download = launch { ytDlp.run(listOf("https://example.invalid")) }
        runCurrent()

        assertEquals("2026.12.12", ytDlp.tryOut(File("/cache/candidate")).stdout)

        val start = listOf("/native/libpython.so", "/engine/start_yt_dlp.py")
        assertEquals(start + "/cache/candidate" + "--version", processes.commands.last())
        assertEquals(environment, processes.environments.last())
        download.cancel()
    }

    @Test
    fun `says why a file does not start`() = runTest {
        suspend fun reason(output: ProcessOutput) = runCatching {
            requireStart("yt-dlp 2", 1.minutes) { output }
        }
            .exceptionOrNull()
            ?.message

        assertNull(reason(ProcessOutput(0, "2026.12.12")))
        assertEquals(
            "yt-dlp 2 does not start on this device (exit code 1)\nImportError: unsupported version",
            reason(ProcessOutput(1, stderr = "ImportError: unsupported version\n")),
        )
        // Android has ended it because of something that apps are not allowed to do.
        assertEquals(
            "yt-dlp 2 does not start on this device (exit code 159)",
            reason(ProcessOutput(159)),
        )
    }

    @Test
    fun `a file that never comes to an end does not start`() = runTest {
        val attempt = runCatching { requireStart("yt-dlp 2", 1.minutes) { awaitCancellation() } }

        assertEquals(
            "yt-dlp 2 does not start on this device, because it takes too long",
            attempt.exceptionOrNull()?.message,
        )
    }
}
