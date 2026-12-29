package app.brokoli5191.selkie.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.storage.MediaLibrary
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What takes space without being of use, in bytes. Null until somebody has looked.
 *
 * @param cache what yt-dlp has found out about websites
 * @param unfinished files of downloads that are gone from the list
 */
data class Leftovers(val cache: Long? = null, val unfinished: Long? = null)

/** @param cache the folder in which yt-dlp keeps what it has found out about websites */
class TroubleshootingViewModel(
    private val library: MediaLibrary,
    private val downloader: Downloader,
    private val reports: Reports,
    private val cache: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val mutableLeftovers = MutableStateFlow(Leftovers())
    val leftovers: StateFlow<Leftovers> = mutableLeftovers.asStateFlow()

    fun measure() {
        viewModelScope.launch { mutableLeftovers.value = measured() }
    }

    /** @return the freed space in bytes */
    suspend fun emptyCache(): Long = free {
        cache.size().also { cache.listFiles()?.forEach(File::deleteRecursively) }
    }

    /** @return the freed space in bytes */
    suspend fun deleteUnfinished(): Long {
        downloader.awaitTasks()
        return free { library.deleteStagingAllBut(::taskIds) }
    }

    private suspend fun free(delete: () -> Long): Long {
        val freed = withContext(dispatcher) { delete() }
        mutableLeftovers.value = measured()
        return freed
    }

    private suspend fun measured(): Leftovers {
        downloader.awaitTasks()
        return withContext(dispatcher) {
            Leftovers(
                cache = cache.size(),
                unfinished = library.sizeOfStagingAllBut(::taskIds),
            )
        }
    }

    fun versions(): String = reports.versions()

    private fun taskIds(): Set<String> = downloader.tasks.value.mapTo(mutableSetOf(), Task::id)

    private fun File.size(): Long = walk().filter(File::isFile).sumOf(File::length)
}
