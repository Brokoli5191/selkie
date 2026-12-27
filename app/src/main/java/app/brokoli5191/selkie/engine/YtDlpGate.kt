package app.brokoli5191.selkie.engine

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
