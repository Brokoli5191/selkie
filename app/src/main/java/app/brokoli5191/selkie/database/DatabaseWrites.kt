package app.brokoli5191.selkie.database

import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lets the app go on if the phone is too full for something in its database. Whoever has typed a
 * command for minutes shall not lose it because of that.
 *
 * @param tellThatPhoneIsFull is called on the main thread
 */
class DatabaseWrites(private val tellThatPhoneIsFull: () -> Unit = {}) {
    /** Returns null if there was no space for what [write] does. */
    suspend fun <T : Any> unlessFull(write: suspend () -> T): T? =
        try {
            write()
        } catch (e: SQLiteFullException) {
            giveUp(e)
        } catch (e: SQLiteDiskIOException) {
            // The same, while SQLite makes one of the files larger that it needs for its work.
            giveUp(e)
        }

    private suspend fun giveUp(e: SQLiteException): Nothing? {
        Log.w("DatabaseWrites", "Could not write to the database", e)
        withContext(Dispatchers.Main) { tellThatPhoneIsFull() }
        return null
    }
}
