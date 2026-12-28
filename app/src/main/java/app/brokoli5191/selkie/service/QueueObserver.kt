package app.brokoli5191.selkie.service

import android.content.Context
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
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
            var before = downloader.tasks.value
            downloader.tasks.collect { tasks ->
                announceResults(before, tasks)
                before = tasks
            }
        }
    }

    /**
     * Makes up for a start that Android refused while the app was in the background. A queue that
     * waits for a network may not change for a long time.
     */
    fun onAppVisible() {
        if (downloader.tasks.value.any { it.state.isActive }) DownloadService.start(context)
    }

    private fun announceResults(before: List<Task>, now: List<Task>) {
        val states = before.associate { it.id to it.state }
        for (task in now) {
            if (states[task.id] == task.state) continue
            if (task.state.isResult) notifications.showResult(task)
            else if (states[task.id]?.isResult == true) notifications.hideResult(task.id)
        }
        (states.keys - now.map(Task::id).toSet()).forEach(notifications::hideResult)
    }

    private val TaskState.isResult: Boolean
        get() = this is TaskState.Completed || this is TaskState.Failed
}
