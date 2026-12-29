package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.errors.PythonErrors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps yt-dlp and its own replacement apart: any number of processes may use it at a time, but it
 * is replaced only while none does, and nobody can start it during that.
 */
class YtDlpGate {
    private val mutex = Mutex()
    private val users = MutableStateFlow(0)

    /** Waits while yt-dlp is being replaced. */
    suspend fun <T> use(block: suspend () -> T): T {
        mutex.withLock { users.update { it + 1 } }
        try {
            return block()
        } finally {
            users.update { it - 1 }
        }
    }

    /** Waits until nobody uses yt-dlp any more. Waiting does not hold back anybody else. */
    suspend fun <T> replace(block: suspend () -> T): T {
        while (true) {
            users.first { it == 0 }
            mutex.withLock { if (users.value == 0) return block() }
        }
    }
}

/**
 * Runs yt-dlp or gallery-dl as soon as everything is there. If Android cannot load Python for it,
 * nothing has happened yet. Then [setup] replaces the files of Python while nobody uses them, and
 * the program starts once more.
 *
 * @param onLine gets a line as well if somebody has asked for that, and it was of no use
 */
internal suspend fun YtDlpGate.runPython(
    setup: EngineSetup,
    onLine: (String) -> Boolean = { true },
    start: suspend () -> ProcessOutput,
): ProcessOutput {
    setup.ensureReady()
    var output = use(start)
    if (output.lacksPython) {
        val wasWanted = replace(setup::repair)
        // Also if there was nothing left to do, because somebody else has repaired it already.
        output = use(start)
        if (output.lacksPython) return if (wasWanted) output.afterLastTry(onLine) else output
    }
    setup.pythonHasStarted()
    return output
}

private val ProcessOutput.lacksPython: Boolean
    get() = !succeeded && PythonErrors.areIn(stderr)

private fun ProcessOutput.afterLastTry(onLine: (String) -> Boolean): ProcessOutput {
    onLine(PythonErrors.STILL_NOT_LOADED)
    return copy(stderr = "${stderr.trimEnd()}\n${PythonErrors.STILL_NOT_LOADED}")
}
