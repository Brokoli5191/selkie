package app.brokoli5191.selkie.engine

import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a program left behind. An exit code other than 0 is a result as well, not an exception. */
data class ProcessOutput(val exitCode: Int, val stdout: String = "", val stderr: String = "") {
    val succeeded: Boolean
        get() = exitCode == 0
}

/** Starts programs. Nothing else in Selkie does. */
interface ProcessRunner {
    /**
     * Runs a program to its end. Canceling the coroutine stops the program and everything it
     * started, and returns only when they are gone.
     *
     * @param answer takes the lines of stdout, which then are missing everywhere else. This is for
     *   programs that say more than the result can hold.
     * @param directory where the program runs, and with it where its relative paths lead. Null for
     *   that of the app, where nothing can be written.
     * @param onLine gets every line of both streams right away, one after the other, on a
     *   background thread. Lines for which it returns false are left out of the result, for example
     *   the thousands about the progress of a download.
     */
    suspend fun run(
        command: List<String>,
        environment: Map<String, String> = emptyMap(),
        answer: ((String) -> Unit)? = null,
        directory: File? = null,
        onLine: (String) -> Boolean = { true },
    ): ProcessOutput
}

class SystemProcessRunner(private val processTree: ProcessTree = ProcessTree()) : ProcessRunner {

    override suspend fun run(
        command: List<String>,
        environment: Map<String, String>,
        answer: ((String) -> Unit)?,
        directory: File?,
        onLine: (String) -> Boolean,
    ): ProcessOutput = coroutineScope {
        val marker = UUID.randomUUID().toString()
        val process =
            ProcessBuilder(command)
                .directory(directory)
                .apply {
                    environment() += environment
                    environment()[ProcessTree.MARKER] = marker
                }
                .start()

        // Undispatched, so there is no moment after the start in which a cancellation is missed.
        val stopper =
            launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    processTree.stop(marker)
                    if (process.isRunning()) process.destroy()
                }
            }

        try {
            // No program may wait for an answer that nobody can type.
            process.outputStream.close()
            val lock = Any()
            val keep: (String) -> Boolean = { line -> synchronized(lock) { onLine(line) } }
            val take: (String) -> Boolean =
                if (answer == null) keep
                else
                    { line ->
                        answer(line)
                        false
                    }
            val stdout = async(Dispatchers.IO) { process.inputStream.collect(take) }
            val stderr = async(Dispatchers.IO) { process.errorStream.collect(keep) }
            val exitCode = withContext(Dispatchers.IO) { process.waitFor() }
            // Its helpers can outlive it, for example if Android stops only the program itself.
            // They also hold its output open, so there would be no end of it.
            withContext(Dispatchers.IO) { processTree.stop(marker) }
            ProcessOutput(exitCode, stdout.await(), stderr.await())
        } finally {
            stopper.cancel()
        }
    }

    private fun InputStream.collect(keep: (String) -> Boolean): String {
        val lines = ArrayDeque<String>()
        val reader = bufferedReader()
        while (true) {
            // The stream of a stopped program breaks off somewhere, that is no error.
            val line = runCatching { reader.readLine() }.getOrNull() ?: break
            if (!keep(line)) continue
            if (lines.size == MAX_LINES) lines.removeFirst()
            lines.addLast(line)
        }
        return lines.joinToString("\n")
    }

    private fun Process.isRunning(): Boolean = runCatching { exitValue() }.isFailure

    private companion object {
        const val MAX_LINES = 10_000
    }
}
