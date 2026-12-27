package app.brokoli5191.selkie.engine

import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertFalse
import org.junit.Test

/** Runs real programs. Android may kill yt-dlp when memory is short, but not its helper. */
class OrphanedProcessTest {
    private val runner = SystemProcessRunner(ProcessTree(kill = ::kill))

    private fun kill(pid: Int) {
        ProcessBuilder("kill", "-9", "$pid").start().waitFor()
    }

    private fun isAlive(pid: Int): Boolean {
        val stat = runCatching { File("/proc/$pid/stat").readText() }.getOrNull() ?: return false
        return stat.substringAfterLast(") ").first() != 'Z'
    }

    @Test
    fun `canceling stops a helper whose parent has died before`() = runBlocking {
        val pids = CompletableDeferred<List<Int>>()
        // The shell ends at once. Its helper keeps the output open, as aria2c does.
        val script = "sleep 30 & echo \$\$ \$!"
        val job =
            launch(Dispatchers.IO) {
                runner.run(listOf("sh", "-c", script)) { line ->
                    pids.complete(line.split(' ').map(String::toInt))
                }
            }
        val (shell, helper) = withTimeout(10.seconds) { pids.await() }
        withTimeout(10.seconds) { while (File("/proc/$shell").exists()) delay(5.milliseconds) }
        // Java notices the end a moment later.
        delay(50.milliseconds)

        job.cancel()
        withTimeoutOrNull(3.seconds) { job.join() }

        val survived = isAlive(helper)
        kill(helper)
        assertFalse("The helper is still running", survived)
    }
}
