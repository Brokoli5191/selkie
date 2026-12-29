package app.brokoli5191.selkie.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.database.DatabaseWrites
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.sizeSoFar
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.SavedFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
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
) {
    /** Whoever has only a few downloads sees all of them at a glance. */
    val hasFilters: Boolean
        get() = items.size >= MANY_DOWNLOADS || filter != HomeFilter()

    private companion object {
        const val MANY_DOWNLOADS = 8
    }
}

class HomeViewModel(
    private val appScope: CoroutineScope,
    private val downloader: Downloader,
    private val history: History,
    private val savedFiles: SavedFiles,
    private val logs: TaskLogs,
    private val reports: Reports,
    private val library: MediaLibrary,
    private val writes: DatabaseWrites = DatabaseWrites(),
) : ViewModel() {
    private val filter = MutableStateFlow(HomeFilter())
    private val checks = MutableStateFlow(0)

    /** Null until the queue and the history have been read. */
    val state: StateFlow<HomeState?> =
        combine(downloadsInQueue(), latestDownloads(), filter) { tasks, (entries, gone), filter ->
                val all = homeSections(tasks, entries)
                HomeState(
                    sections =
                        if (filter == HomeFilter()) all else homeSections(tasks, entries, filter),
                    filter = filter,
                    isEmpty = tasks.isEmpty() && entries.isEmpty(),
                    withoutFiles = gone,
                    items = all.flatMap { it.items }.associateBy { it.key },
                )
            }
            // Sorting must not hold up whatever moves on the page at the same time.
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** By the ID of the task. Changes several times a second. */
    val progress: StateFlow<Map<String, Progress>> = downloader.progress

    /** Of recordings, in seconds. The queue forgets it when one waits, has failed or gets saved. */
    private val lengths = mutableMapOf<String, Int>()

    init {
        viewModelScope.launch {
            progress.collect { all ->
                all.forEach { (id, progress) -> progress.secondsRecorded?.let { lengths[id] = it } }
            }
        }
    }

    private fun downloadsInQueue(): Flow<List<Task>> =
        downloader.tasks.onStart { downloader.awaitTasks() }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun latestDownloads(): Flow<Pair<List<HistoryEntry>, Set<String>>> =
        combine(history.latest(LATEST_DOWNLOADS), checks) { entries, _ -> entries }
            .mapLatest { entries ->
                val gone = history.withoutFiles(entries)
                entries to
                    entries
                        .filter { it.id in gone }
                        .mapTo(mutableSetOf()) { HomeItem.InHistory(it).key }
            }

    /** Files can be deleted while the user is somewhere else. */
    fun checkFiles() = checks.update { it + 1 }

    /** What there is already of [tasks], in bytes. */
    suspend fun sizeSoFar(tasks: List<Task>): Long =
        withContext(Dispatchers.IO) { library.sizeSoFar(tasks) }

    /** The files of a download, without those that somebody has deleted. */
    suspend fun filesOf(item: HomeItem): List<String> =
        withContext(Dispatchers.IO) { item.files.filter(savedFiles::exists) }

    fun toggle(state: HomeFilter.StateFilter) = filter.update { it.toggled(state) }

    fun toggle(type: MediaType) = filter.update { it.toggled(type) }

    fun removeStopped(ids: Set<String>) = downloader.removeStopped(ids)

    fun cancel(task: Task) = downloader.cancel(task.id)

    fun restart(taskId: String) = downloader.restart(taskId)

    fun restartAll(tasks: List<Task>) = downloader.restartAll(tasks)

    fun updateAndRestart(task: Task) = downloader.updateAndRestart(task.id)

    fun restartInSpiteOfArchive(task: Task) = downloader.restartInSpiteOfArchive(task.id)

    fun allow(task: Task, consent: Consent) = downloader.allow(task.id, consent)

    fun tryNow(task: Task) = downloader.tryNow(task.id)

    /**
     * Takes a download out of the list. The user can be gone before the files are.
     *
     * @return whether everything is gone in the end
     */
    fun remove(item: HomeItem, withFiles: Boolean): Deferred<Boolean> =
        when (item) {
            is HomeItem.InQueue -> {
                downloader.remove(item.task.id)
                val files = if (withFiles) item.files else emptyList()
                appScope.async(Dispatchers.IO) { savedFiles.delete(files).isEmpty() }
            }

            is HomeItem.InHistory -> {
                item.entry.taskId?.let(downloader::remove)
                appScope.async {
                    // If the phone is full, there is a message about that already.
                    writes.unlessFull { history.remove(listOf(item.entry), withFiles) } ?: true
                }
            }
        }

    /**
     * Brings back what [remove] has taken out of the history without its files.
     *
     * @param removal what [remove] has returned
     */
    fun restore(entry: HistoryEntry, removal: Deferred<Boolean>) {
        appScope.launch {
            removal.join()
            writes.unlessFull { history.restore(listOf(entry)) }
        }
    }

    /** Of a live stream that has not been saved yet, in seconds. Null if nobody knows. */
    fun lengthOf(recording: Task): Int? = lengths[recording.id]

    /** Everything that somebody needs to find out why a download has failed. */
    suspend fun reportAbout(task: Task): String =
        withContext(Dispatchers.IO) { reports.about(task, logs.read(task.id)) }
}
