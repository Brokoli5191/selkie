package app.brokoli5191.selkie.service

import android.content.Context
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.needSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Keeps the rest of Android informed about the queue for as long as the app lives.
 *
 * @param onQueueEmpty is called when nothing is running or waiting any more
 */
class QueueObserver(
    private val context: Context,
    private val downloader: Downloader,
    private val notifications: DownloadNotifications,
    private val onQueueEmpty: () -> Unit,
) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            var isStarted = false
            var wasActive = false
            downloader.tasks.collect { tasks ->
                val isActive = tasks.any { it.state.isActive }
                // If Android refuses it, the next change in the queue is another chance.
                isStarted = isActive && (isStarted || DownloadService.start(context))
                if (wasActive && !isActive) onQueueEmpty()
                wasActive = isActive
            }
        }
        scope.launch {
            // What the last session has left is no news.
            downloader.awaitTasks()
            var before = downloader.tasks.value
            downloader.tasks.collect { tasks ->
                announceResults(before, tasks)
                before = tasks
            }
        }
    }

    /**
     * Makes up for a start that Android refused while the app was in the background. A queue that
     * waits for a network may not change for a long time. And whoever comes back from Android's
     * page for the storage does not want to wait any longer.
     */
    fun onAppVisible() {
        if (downloader.tasks.value.any { it.state.isActive }) DownloadService.start(context)
        downloader.lookForSpace()
    }

    private fun announceResults(before: List<Task>, now: List<Task>) {
        val states = before.associate { it.id to it.state }
        val gone = states.keys - now.map(Task::id).toSet()
        val again = now.filter { !it.state.isResult && states[it.id]?.isResult == true }
        notifications.hideResults(gone + again.map(Task::id))
        now.filter { it.state.isResult && it.state != states[it.id] }
            .forEach(notifications::showResult)
        if (now.needSpace && !before.needSpace) notifications.showFullStorage()
        if (before.needSpace && !now.needSpace) notifications.hideFullStorage()
    }

    private val TaskState.isResult: Boolean
        get() = this is TaskState.Completed || this is TaskState.Failed
}
