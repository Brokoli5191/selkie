package app.brokoli5191.selkie.settings

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.update.AppUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Knows the moments that are good for updates. Whether it is time for one is up to [ToolUpdates]
 * and [AppUpdates].
 *
 * The start of the app is not enough: Android keeps its window in the background for days, and
 * whoever only shares links with Selkie never opens it.
 */
class UpdateChecks(
    private val scope: CoroutineScope,
    private val updatesOf: (Tool) -> ToolUpdates,
    private val app: AppUpdates,
) {
    private val mutex = Mutex()

    /** Somebody opens the app or comes back to it. */
    fun onAppVisible() {
        updateTools()
        scope.launch { app.checkIfDue() }
    }

    /** The last download is done, so nobody has to wait for an update. */
    fun onQueueEmpty() = updateTools()

    /** One after the other. Each of them needs the phone's whole power for a moment. */
    private fun updateTools() {
        scope.launch { mutex.withLock { Tool.entries.forEach { updatesOf(it).updateIfDue() } } }
    }
}
