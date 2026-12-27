package app.brokoli5191.selkie.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import kotlinx.coroutines.flow.Flow

/** Commands that the user wrote, and the options that can be added to them with a tap. */
@Dao
interface CommandDao {
    @Query("SELECT * FROM CommandTemplate ORDER BY name COLLATE NOCASE, id")
    fun templates(): Flow<List<CommandTemplate>>

    @Query("SELECT * FROM CommandTemplate WHERE id = :id")
    suspend fun template(id: Int): CommandTemplate?

    /** @return the ID if the template is new, otherwise -1 */
    @Upsert suspend fun save(template: CommandTemplate): Long

    @Query("DELETE FROM CommandTemplate WHERE id IN (:ids)")
    suspend fun deleteTemplates(ids: List<Int>)

    @Query("DELETE FROM CommandTemplate") suspend fun clearTemplates()

    @Query("SELECT * FROM OptionShortcut ORDER BY option COLLATE NOCASE")
    fun shortcuts(): Flow<List<OptionShortcut>>

    @Insert suspend fun add(shortcut: OptionShortcut)

    @Query("DELETE FROM OptionShortcut WHERE option = :option")
    suspend fun deleteShortcut(option: String)

    @Query("DELETE FROM OptionShortcut") suspend fun clearShortcuts()
}
