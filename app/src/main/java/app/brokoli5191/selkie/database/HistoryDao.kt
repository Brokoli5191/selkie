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

    @Insert suspend fun insert(files: List<DownloadedFile>)

    /** Adds an entry. If another one had a file at the same place, it loses it. */
    @Transaction
    suspend fun add(entry: StoredEntry) {
        entry.files.forEach { forget(it.path) }
        val id = insert(entry.info).toInt()
        insert(entry.files.map { it.copy(entryId = id) })
    }

    @Transaction
    suspend fun forget(path: String) {
        val entries = entriesWith(path)
        deleteFile(path)
        entries.filter { fileCount(it) == 0 }.let { delete(it) }
    }

    @Query("SELECT DISTINCT entryId FROM DownloadedFile WHERE path = :path")
    suspend fun entriesWith(path: String): List<Int>

    @Query("SELECT COUNT(*) FROM DownloadedFile WHERE entryId = :entryId")
    suspend fun fileCount(entryId: Int): Int

    @Query("DELETE FROM DownloadedFile WHERE path = :path") suspend fun deleteFile(path: String)

    @Query("DELETE FROM DownloadedVideoInfo WHERE id IN (:ids)") suspend fun delete(ids: List<Int>)
}
