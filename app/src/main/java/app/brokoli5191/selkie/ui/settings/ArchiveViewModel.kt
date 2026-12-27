package app.brokoli5191.selkie.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.download.ArchiveEntry
import app.brokoli5191.selkie.download.DownloadArchive
import app.brokoli5191.selkie.download.archiveEntriesIn
import app.brokoli5191.selkie.history.HistoryEntry
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** @param title as it stands in the history, or null if this is not in there any more */
data class ArchiveItem(val entry: ArchiveEntry, val title: String?)

/**
 * @param items what fits the search, the latest first
 * @param count how many there are, whatever somebody searches for
 */
data class ArchiveState(val items: List<ArchiveItem>, val count: Int, val query: String = "")

/** Something that the page has to say. */
sealed interface ArchiveNews {
    /** The file could not be changed. */
    data object Failed : ArchiveNews

    /** There was nothing to import. */
    data object NoEntries : ArchiveNews

    /** @param count how many of the imported entries were not there before */
    data class Imported(val count: Int) : ArchiveNews
}

/** @param history knows the titles, which yt-dlp does not note */
class ArchiveViewModel(
    private val archive: DownloadArchive,
    private val appScope: CoroutineScope,
    history: Flow<List<HistoryEntry>>,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val entries = MutableStateFlow<List<ArchiveEntry>?>(null)
    private val query = MutableStateFlow("")
    private val mutableNews = MutableStateFlow<ArchiveNews?>(null)

    /** Null as soon as somebody has been told. */
    val news: StateFlow<ArchiveNews?> = mutableNews.asStateFlow()

    /** Null until the file has been read. */
    val state: StateFlow<ArchiveState?> =
        combine(items(history), query) { items, query ->
                ArchiveState(items.filter { it.fits(query) }, items.size, query)
            }
            .flowOn(dispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun items(history: Flow<List<HistoryEntry>>): Flow<List<ArchiveItem>> =
        combine(entries.filterNotNull(), history.map(::titles)) { entries, titles ->
            entries.map { ArchiveItem(it, titles[it]) }
        }

    /** yt-dlp can have added something while the page was not in view. */
    fun refresh() {
        viewModelScope.launch { read() }
    }

    fun search(text: String) = query.update { text }

    fun remove(item: ArchiveItem) = remove(listOf(item))

    /** Removes everything that fits the search. */
    fun removeFound() {
        state.value?.items?.let(::remove)
    }

    /** Adds what another program has noted. */
    fun import(text: String) {
        val more = archiveEntriesIn(text)
        if (more.isEmpty()) {
            mutableNews.value = ArchiveNews.NoEntries
        } else {
            change {
                mutableNews.value = ArchiveNews.Imported(archive.add(more))
                read()
            }
        }
    }

    fun onNewsShown() = mutableNews.update { null }

    private fun remove(items: List<ArchiveItem>) {
        val gone = items.mapTo(hashSetOf(), ArchiveItem::entry)
        entries.update { it.orEmpty() - gone }
        change { archive.remove(gone) }
    }

    /** The user can be gone before this is done. */
    private fun change(work: suspend () -> Unit) {
        appScope.launch {
            try {
                work()
            } catch (e: IOException) {
                Log.w("ArchiveViewModel", "Could not change the archive", e)
                mutableNews.value = ArchiveNews.Failed
                read()
            }
        }
    }

    private suspend fun read() {
        try {
            entries.value = archive.entries()
        } catch (e: IOException) {
            Log.w("ArchiveViewModel", "Could not read the archive", e)
            entries.update { it.orEmpty() }
        }
    }
}

private fun titles(history: List<HistoryEntry>): Map<ArchiveEntry, String> =
    history
        .filter { it.title.isNotBlank() }
        .associate { ArchiveEntry("${it.website.lowercase()} ${it.mediaId}") to it.title }

private fun ArchiveItem.fits(query: String): Boolean {
    val words = query.trim()
    return title?.contains(words, ignoreCase = true) == true ||
        entry.line.contains(words, ignoreCase = true)
}
