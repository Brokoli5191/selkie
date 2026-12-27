package app.brokoli5191.selkie.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import app.brokoli5191.selkie.database.objects.DownloadedFile
import app.brokoli5191.selkie.database.objects.DownloadedVideoInfo
import kotlinx.coroutines.flow.Flow

/** A row of the history with the rows of its files. */
data class StoredEntry(
    @Embedded val info: DownloadedVideoInfo,
    @Relation(parentColumn = "id", entityColumn = "entryId") val files: List<DownloadedFile>,
)

@Dao
interface HistoryDao {
    /** The latest first, and those without a date at the end. */
    @Transaction
    @Query("SELECT * FROM DownloadedVideoInfo ORDER BY finishedAt DESC, id DESC LIMIT :limit")
    fun latest(limit: Int): Flow<List<StoredEntry>>

    @Transaction
    @Query("SELECT * FROM DownloadedVideoInfo ORDER BY finishedAt DESC, id DESC")
    fun all(): Flow<List<StoredEntry>>

    @Insert suspend fun insert(info: DownloadedVideoInfo): Long

    @Insert suspend fun insertAll(infos: List<DownloadedVideoInfo>)

    @Insert suspend fun insert(files: List<DownloadedFile>)

    /**
     * Adds an entry. If another one had a file at the same place, it loses it. A task can come
     * twice, if the app has ended before it was noted as done, and belongs to the latest one then.
     */
    @Transaction
    suspend fun add(entry: StoredEntry) {
        entry.files.forEach { forget(it.path) }
        entry.info.taskId?.let { forgetTask(it) }
        val id = insert(entry.info).toInt()
        insert(entry.files.map { it.copy(entryId = id) })
    }

    /** Adds entries that come from somewhere else. The last one is the latest. */
    @Transaction
    suspend fun addAll(entries: List<StoredEntry>) {
        for (entry in entries) {
            val id = insert(entry.info.copy(id = 0)).toInt()
            insert(entry.files.map { it.copy(id = 0, entryId = id) })
        }
    }

    @Query("DELETE FROM DownloadedVideoInfo") suspend fun clear()

    /** Puts back what was deleted a moment ago, with the IDs that it had. */
    @Transaction
    suspend fun restore(entries: List<StoredEntry>) {
        insertAll(entries.map { it.info })
        insert(entries.flatMap { it.files })
    }

    @Transaction
    suspend fun forget(path: String) {
        val entries = entriesWith(path)
        deleteFile(path)
        entries.filter { fileCount(it) == 0 }.let { delete(it) }
    }

    @Query("UPDATE DownloadedVideoInfo SET taskId = NULL WHERE taskId = :taskId")
    suspend fun forgetTask(taskId: String)

    @Query("SELECT DISTINCT entryId FROM DownloadedFile WHERE path = :path")
    suspend fun entriesWith(path: String): List<Int>

    @Query("SELECT COUNT(*) FROM DownloadedFile WHERE entryId = :entryId")
    suspend fun fileCount(entryId: Int): Int

    @Query("DELETE FROM DownloadedFile WHERE path = :path") suspend fun deleteFile(path: String)

    @Query("DELETE FROM DownloadedVideoInfo WHERE id IN (:ids)") suspend fun delete(ids: List<Int>)

    /** SQLite takes only 999 values in one statement on older phones. */
    @Transaction suspend fun deleteAll(ids: List<Int>) = ids.chunked(500).forEach { delete(it) }
}
