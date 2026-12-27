package app.brokoli5191.selkie.engine

import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs real programs, because everything interesting here happens between processes. */
class SystemProcessRunnerTest {
    private val runner =
        SystemProcessRunner(
            ProcessTree(kill = { pid -> ProcessBuilder("kill", "-9", "$pid").start().waitFor() }),
        )

    private fun shell(script: String) = listOf("sh", "-c", script)

    @Test
    fun `keeps the two streams apart and reports the exit code`() = runBlocking {
        val output = runner.run(shell("echo out; echo err >&2; exit 3"))

        assertEquals(ProcessOutput(3, "out", "err"), output)
        assertFalse(output.succeeded)
    }

    @Test
    fun `passes the environment on`() = runBlocking {
        val output = runner.run(shell("echo \$GREETING"), mapOf("GREETING" to "servus"))

        assertEquals("servus", output.stdout)
    }

    @Test
    fun `leaves out the lines that the caller does not want`() = runBlocking {
        val seen = mutableListOf<String>()

        val output =
            runner.run(shell("echo 1; echo 2; echo 3")) {
                seen += it
                it != "2"
            }

        assertEquals(listOf("1", "2", "3"), seen)
        assertEquals("1\n3", output.stdout)
    }

    @Test
    fun `does not wait for input`() = runBlocking {
        withTimeout(10.seconds) { assertEquals("done", runner.run(shell("cat; echo done")).stdout) }
    }

    @Test
    fun `reads more than fits into the buffer of a pipe`() = runBlocking {
        val output = runner.run(shell("seq 1 200000; seq 1 200000 >&2"))

        assertEquals("200000", output.stdout.lines().last())
        assertEquals("200000", output.stderr.lines().last())
        assertEquals(10_000, output.stdout.lines().size)
    }

    @Test
    fun `an answer can be as long as it wants`() = runBlocking {
        val answer = mutableListOf<String>()

        val output = runner.run(shell("seq 1 50000; echo done >&2"), answer = answer::add)

        assertEquals((1..50_000).map(Int::toString), answer)
        assertEquals("", output.stdout)
        assertEquals("done", output.stderr)
    }

    @Test
    fun `a program that does not exist is an exception`() {
        assertThrows(IOException::class.java) {
            runBlocking { runner.run(listOf("/does/not/exist")) }
        }
    }

    @Test
    fun `canceling also stops what the program started`() = runBlocking {
        val pids = CompletableDeferred<List<Int>>()
        // The inner shell gets a session of its own, as a helper could do it.
        val script = "setsid sh -c 'echo \$\$; sleep 60' & sleep 0.2; echo \$\$; wait"
        val lines = mutableListOf<Int>()
        val job =
            launch(Dispatchers.IO) {
                runner.run(shell(script)) {
                    lines += it.toInt()
                    if (lines.size == 2) pids.complete(lines)
                    true
                }
            }
        val started = withTimeout(10.seconds) { pids.await() }
        assertTrue(started.all(::isAlive))

        withTimeout(10.seconds) { job.cancelAndJoin() }

        assertTrue(started.none(::isAlive))
    }

    private fun isAlive(pid: Int): Boolean {
        val stat = runCatching { File("/proc/$pid/stat").readText() }.getOrNull() ?: return false
        return stat.substringAfterLast(") ").first() != 'Z'
    }
}
