package app.brokoli5191.selkie.cookies

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import android.webkit.CookieManager
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * The logins that the user made in the built-in browser. WebView keeps them, and the programs that
 * download get a copy.
 */
class CookieStore(private val context: Context) {
    private val file = File(context.noBackupFilesDir, "cookies.txt")
    private val copies = File(context.cacheDir, "cookies")

    /** Brings the file for the other programs up to date. Returns what is in there. */
    suspend fun export(): List<Cookie> =
        withContext(Dispatchers.IO) {
            val cookies = read()
            file.writeText(cookies.toNetscapeFile())
            cookies
        }

    /** Logs out everywhere. */
    suspend fun clear() {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                CookieManager.getInstance().removeAllCookies { continuation.resume(Unit) }
            }
        }
        export()
    }

    /**
     * Gives [block] a file of its own with the cookies. yt-dlp writes to that file when it ends,
     * and with a common one another process could find it half-written.
     */
    suspend fun <T> lend(block: suspend (File) -> T): T {
        val copy = File(copies, "${UUID.randomUUID()}.txt")
        try {
            withContext(Dispatchers.IO) {
                copies.mkdirs()
                if (!file.exists()) export()
                file.copyTo(copy)
            }
            return block(copy)
        } finally {
            copy.delete()
        }
    }

    /** Deletes the copies of processes that did not get to do it themselves. */
    fun deleteCopies() {
        copies.deleteRecursively()
    }

    // CookieManager tells only names and values, so ask its database for the rest.
    private fun read(): List<Cookie> {
        val database = File(context.dataDir, "app_webview/Default/Cookies")
        return try {
            CookieManager.getInstance().flush()
            if (!database.exists()) return emptyList()
            SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READONLY).use {
                it.query("cookies", COLUMNS, null, null, null, null, null).use { row ->
                    buildList {
                        while (row.moveToNext()) {
                            this +=
                                Cookie(
                                    host = row.getString(0),
                                    name = row.getString(1),
                                    value = row.getString(2),
                                    path = row.getString(3),
                                    isSecure = row.getInt(4) == 1,
                                    expiresAt = row.getLong(5).toUnixTime(),
                                )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // There may be no WebView on this device, or one that keeps its cookies elsewhere.
            Log.w(TAG, "Could not read the cookies", e)
            emptyList()
        }
    }

    /** Chromium counts microseconds since 1601. */
    private fun Long.toUnixTime(): Long? =
        if (this == 0L) null else this / 1_000_000 - SECONDS_FROM_1601_TO_1970

    private companion object {
        const val TAG = "CookieStore"
        const val SECONDS_FROM_1601_TO_1970 = 11_644_473_600L
        val COLUMNS = arrayOf("host_key", "name", "value", "path", "is_secure", "expires_utc")
    }
}
