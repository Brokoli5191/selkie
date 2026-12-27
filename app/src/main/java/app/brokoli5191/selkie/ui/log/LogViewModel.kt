package app.brokoli5191.selkie.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class LogViewModel(
    private val taskId: String,
    private val downloader: Downloader,
    logs: TaskLogs,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    /** Null if the task is not in the list any more. */
    val task: StateFlow<Task?> =
        downloader.tasks
            .map { it.withId(taskId) }
            .shareAs(state = downloader.tasks.value.withId(taskId))

    /** Null while the task is not running. */
    val progress: StateFlow<Progress?> =
        downloader.progress.map { it[taskId] }.shareAs(downloader.progress.value[taskId])

    private var latest = LogText()

    /** Null until it has been read. */
    val text: StateFlow<LogText?> =
        combine(logs.lines(taskId), task) { lines, task -> lines.ifEmpty { task.problem() } }
            .map { lines -> latest.changedTo(lines).also { latest = it } }
            .flowOn(dispatcher)
            .shareAs(null)

    fun cancel() = downloader.cancel(taskId)

    /** Tries again or goes on where it was. */
    fun restart() = downloader.restart(taskId)

    /** Something can fail before there is a program that prints anything. */
    private fun Task?.problem(): List<String> =
        (this?.state as? TaskState.Failed)?.error?.message?.ifBlank { null }?.lines().orEmpty()

    private fun List<Task>.withId(id: String): Task? = find { it.id == id }

    private fun <T> Flow<T>.shareAs(state: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), state)
}
