package app.brokoli5191.selkie.service

import android.content.Context
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps the rest of Android informed about the queue for as long as the app lives. */
class QueueObserver(
    private val context: Context,
    private val downloader: Downloader,
    private val notifications: DownloadNotifications,
) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            downloader.tasks
                .map { tasks -> tasks.any { it.state.isActive } }
                .distinctUntilChanged()
                .collect { isActive -> if (isActive) DownloadService.start(context) }
        }
        scope.launch {
            var before = downloader.tasks.value
            downloader.tasks.collect { tasks ->
                announceResults(before, tasks)
                before = tasks
            }
        }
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
