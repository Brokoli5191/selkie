package app.brokoli5191.selkie.history

import app.brokoli5191.selkie.database.HistoryDao
import app.brokoli5191.selkie.database.StoredEntry
import app.brokoli5191.selkie.database.objects.DownloadedFile
import app.brokoli5191.selkie.database.objects.DownloadedVideoInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** A history that is gone when the test is over, without the threads of a real database. */
class FakeHistoryDao : HistoryDao {
    private val entries = MutableStateFlow(emptyList<StoredEntry>())
    private var lastId = 0
    private var lastFileId = 0

    override fun all(): Flow<List<StoredEntry>> = entries.map { all ->
        all.sortedWith(compareBy({ -it.info.finishedAt }, { -it.info.id }))
    }

    override fun latest(limit: Int): Flow<List<StoredEntry>> = all().map { it.take(limit) }

    override suspend fun insert(info: DownloadedVideoInfo): Long {
        val id = if (info.id == 0) lastId + 1 else info.id
        check(entries.value.none { it.info.id == id }) { "There is a $id already" }
        lastId = maxOf(lastId, id)
        entries.update { it + StoredEntry(info.copy(id = id), emptyList()) }
        return id.toLong()
    }

    override suspend fun clear() = entries.update { emptyList() }

    override suspend fun insertAll(infos: List<DownloadedVideoInfo>) = infos.forEach { insert(it) }

    override suspend fun insert(files: List<DownloadedFile>) {
        val new = files.map { it.copy(id = ++lastFileId) }.groupBy { it.entryId }
        entries.update { all ->
            all.map { it.copy(files = it.files + new[it.info.id].orEmpty()) }
        }
    }

    override suspend fun forgetTask(taskId: String) = entries.update { all ->
        all.map { entry ->
            if (entry.info.taskId != taskId) entry
            else entry.copy(info = entry.info.copy(taskId = null))
        }
    }

    override suspend fun entriesWith(path: String): List<Int> =
        entries.value.filter { entry -> entry.files.any { it.path == path } }.map { it.info.id }

    override suspend fun fileCount(entryId: Int): Int =
        entries.value.find { it.info.id == entryId }?.files.orEmpty().size

    override suspend fun deleteFile(path: String) = entries.update { all ->
        all.map { entry -> entry.copy(files = entry.files.filter { it.path != path }) }
    }

    override suspend fun delete(ids: List<Int>) = entries.update { all ->
        all.filter { it.info.id !in ids }
    }
}
