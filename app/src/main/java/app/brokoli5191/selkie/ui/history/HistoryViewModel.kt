package app.brokoli5191.selkie.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.database.DatabaseWrites
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.SavedFiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryState(
    val list: HistoryList = HistoryList(),
    /** The IDs of the chosen ones. All of them are in the [list], nothing hides among them. */
    val chosen: Set<Int> = emptySet(),
    /** The IDs of those that were deleted with another app. */
    val withoutFiles: Set<Int> = emptySet(),
) {
    /** In the order of the [list]. */
    val chosenEntries: List<HistoryEntry>
        get() = list.entries.values.filter { it.id in chosen }
}

class HistoryViewModel(
    private val appScope: CoroutineScope,
    private val downloader: Downloader,
    private val history: History,
    private val savedFiles: SavedFiles,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val writes: DatabaseWrites = DatabaseWrites(),
) : ViewModel() {
    private val filter = MutableStateFlow(HistoryFilter())
    private val chosen = MutableStateFlow(emptySet<Int>())
    private val checks = MutableStateFlow(0)
    private var removal: Job? = null

    private val index: Flow<HistoryIndex> =
        history.entries
            .map { HistoryIndex(it, savedFiles::nameOf) }
            .flowOn(dispatcher)
            .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** Null until the history has been read. */
    val state: StateFlow<HistoryState?> =
        combine(foundEntries(), chosen, withoutFiles()) { list, chosen, gone ->
                HistoryState(list, chosen.intersect(list.entries.keys), gone)
            }
            .flowOn(dispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun foundEntries(): Flow<HistoryList> =
        combine(index, filter) { index, filter -> index.find(filter) }
            // Whatever goes out of view must not come back as a chosen one.
            .onEach { list -> chosen.update { it.intersect(list.entries.keys) } }

    /** Keeps what it knew while it checks again, because an SD card takes its time. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun withoutFiles(): Flow<Set<Int>> {
        var known = emptySet<Int>()
        return combine(index, checks) { index, _ -> index.entries }
            .transformLatest { entries ->
                emit(known)
                for (some in entries.chunked(CHECKED_AT_ONCE)) {
                    known = known - some.map { it.id }.toSet() + history.withoutFiles(some)
                    emit(known)
                }
            }
            .distinctUntilChanged()
    }

    /** Files can be deleted while the user is somewhere else. */
    fun checkFiles() = checks.update { it + 1 }

    /** @param words all of them have to be somewhere in an entry */
    fun search(words: String) = filter.update { it.copy(words = words) }

    fun toggle(type: MediaType) = filter.update { it.toggled(type) }

    fun toggle(website: String) = filter.update { it.toggled(website) }

    /** Chooses an entry, or lets go of it if it is chosen already. */
    fun toggle(entry: HistoryEntry) = chosen.update {
        if (entry.id in it) it - entry.id else it + entry.id
    }

    fun chooseAll() {
        chosen.value = state.value?.list?.entries?.keys.orEmpty()
    }

    fun chooseNone() {
        chosen.value = emptySet()
    }

    suspend fun filesOf(entries: List<HistoryEntry>): List<String> = history.filesOf(entries)

    /**
     * Takes entries out of the history. The user can be gone before the files are.
     *
     * @return whether all of them are gone in the end
     */
    fun remove(entries: List<HistoryEntry>, withFiles: Boolean): Deferred<Boolean> {
        chooseNone()
        entries.mapNotNull { it.taskId }.forEach(downloader::remove)
        return appScope
            .async {
                // If the phone is full, there is a message about that already.
                writes.unlessFull { history.remove(entries, withFiles) } ?: true
            }
            .also { removal = it }
    }

    /** Brings back what [remove] has taken away without the files. */
    fun restore(entries: List<HistoryEntry>) {
        val removal = removal
        appScope.launch {
            removal?.join()
            writes.unlessFull { history.restore(entries) }
        }
    }

    private companion object {
        /** The rows at the top of the list do not wait for the rest. */
        const val CHECKED_AT_ONCE = 100
    }
}
