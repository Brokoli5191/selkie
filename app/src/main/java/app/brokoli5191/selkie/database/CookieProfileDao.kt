package app.brokoli5191.selkie.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import app.brokoli5191.selkie.database.objects.CookieProfile
import kotlinx.coroutines.flow.Flow

/** The websites at which the user has logged in. */
@Dao
interface CookieProfileDao {
    @Query("SELECT * FROM CookieProfile ORDER BY url") fun all(): Flow<List<CookieProfile>>

    @Upsert suspend fun save(profile: CookieProfile)

    @Delete suspend fun delete(profile: CookieProfile)

    @Query("DELETE FROM CookieProfile") suspend fun clear()
}
