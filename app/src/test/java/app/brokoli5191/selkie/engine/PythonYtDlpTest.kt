package app.brokoli5191.selkie.engine

import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PythonYtDlpTest {
    private val runtime =
        PythonRuntime(File("/native"), File("/packages"), File("/engine/yt-dlp"), File("/tmp"))
    private val gate = YtDlpGate()
    private val processes = FakeProcessRunner { command, _ -> answer(command) }

    private var answer: suspend (command: List<String>) -> ProcessOutput = { ProcessOutput(0) }
    private var prepare: suspend () -> Unit = {}

    private val ytDlp =
        PythonYtDlp(processes, runtime, gate, File("/data/cache/yt-dlp")) { prepare() }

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
        assertEquals(runtime.environment, processes.environments.single())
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
        assertEquals(runtime.environment, processes.environments.last())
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
