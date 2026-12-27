package app.brokoli5191.selkie.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.AvailableUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeState(
    val sections: List<HomeSection> = emptyList(),
    val filter: HomeFilter = HomeFilter(),
    /** Whether there is nothing at all, whatever the [filter] says. */
    val isEmpty: Boolean = false,
    /** The keys of those that were deleted with another app. */
    val withoutFiles: Set<String> = emptySet(),
    /** Everything by its key, whatever the [filter] says. */
    val items: Map<String, HomeItem> = emptyMap(),
)

class HomeViewModel(
    private val appScope: CoroutineScope,
    private val downloader: Downloader,
    private val history: History,
    private val savedFiles: SavedFiles,
    private val logs: TaskLogs,
    private val reports: Reports,
    updates: AppUpdates,
) : ViewModel() {
    private val filter = MutableStateFlow(HomeFilter())
    private val visits = MutableStateFlow(0)

    /** Null until the history has been read. */
    val state: StateFlow<HomeState?> =
        combine(downloader.tasks, latestDownloads(), filter) { tasks, (entries, gone), filter ->
                HomeState(
                    sections = homeSections(tasks, entries, filter),
                    filter = filter,
                    isEmpty = tasks.isEmpty() && entries.isEmpty(),
                    withoutFiles = gone,
                    items =
                        homeSections(tasks, entries).flatMap { it.items }.associateBy { it.key },
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** By the ID of the task. Changes several times a second. */
    val progress: StateFlow<Map<String, Progress>> = downloader.progress

    val appUpdate: StateFlow<AvailableUpdate?> = updates.available

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun latestDownloads(): Flow<Pair<List<HistoryEntry>, Set<String>>> =
        combine(history.latest(LATEST), visits) { entries, _ -> entries }
            .mapLatest { entries ->
                val gone = history.withoutFiles(entries)
                entries to
                    entries
                        .filter { it.id in gone }
                        .mapTo(mutableSetOf()) { HomeItem.InHistory(it).key }
            }

    /** Files can be deleted while the user is somewhere else. */
    fun onVisible() = visits.update { it + 1 }

    fun toggle(state: HomeFilter.StateFilter) = filter.update { it.toggled(state) }

    fun toggle(type: MediaType) = filter.update { it.toggled(type) }

    fun cancel(task: Task) = downloader.cancel(task.id)

    fun restart(task: Task) = downloader.restart(task.id)

    fun updateAndRestart(task: Task) = downloader.updateAndRestart(task.id)

    fun restartInSpiteOfArchive(task: Task) = downloader.restartInSpiteOfArchive(task.id)

    fun allowMobileData(task: Task) = downloader.allowMobileData(task.id)

    /** Takes a download out of the list. The user can be gone before the files are. */
    fun remove(item: HomeItem, withFiles: Boolean) {
        when (item) {
            is HomeItem.InQueue -> {
                downloader.remove(item.task.id)
                val files = (item.task.state as? TaskState.Completed)?.files.orEmpty()
                if (withFiles) appScope.launch(Dispatchers.IO) { savedFiles.delete(files) }
            }

            is HomeItem.InHistory -> {
                item.entry.taskId?.let(downloader::remove)
                appScope.launch { history.remove(listOf(item.entry), withFiles) }
            }
        }
    }

    /** Everything that somebody needs to find out why a download has failed. */
    suspend fun reportAbout(task: Task): String =
        withContext(Dispatchers.IO) { reports.about(task, logs.read(task.id)) }

    private companion object {
        /** The rest is one tap away. */
        const val LATEST = 40
    }
}
