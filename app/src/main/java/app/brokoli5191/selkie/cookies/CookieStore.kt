package app.brokoli5191.selkie.cookies

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import android.webkit.CookieManager
import app.brokoli5191.selkie.storage.writeAtomically
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The logins that the user made in the built-in browser. WebView keeps them, and the programs that
 * download get a copy.
 */
class CookieStore(private val context: Context) {
    private val file = File(context.noBackupFilesDir, "cookies.txt")
    private val writing = Mutex()

    private val allCopies = File(context.cacheDir, "cookies")

    /** Every start of the app has its own folder. What is in the others is not used any more. */
    private val copies = File(allCopies, UUID.randomUUID().toString())

    /**
     * Brings the file for the other programs up to date. If the cookies cannot be read, the file
     * stays as it is, so that nobody is logged out by that.
     *
     * @return the cookies, or an empty list if they cannot be read
     */
    suspend fun export(): List<Cookie> =
        withContext(Dispatchers.IO) {
            writing.withLock {
                val cookies = read()
                if (cookies != null || !file.exists()) write(cookies.orEmpty())
                cookies.orEmpty()
            }
        }

    /** Logs out everywhere. */
    suspend fun clear() {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                CookieManager.getInstance().removeAllCookies { continuation.resume(Unit) }
            }
        }
        withContext(Dispatchers.IO) { writing.withLock { write(emptyList()) } }
    }

    private fun write(cookies: List<Cookie>) = file.writeAtomically(cookies.toNetscapeFile())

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
    fun deleteOldCopies() {
        allCopies.listFiles().orEmpty().filter { it != copies }.forEach(File::deleteRecursively)
    }

    // CookieManager tells only names and values, so ask its database for the rest.
    private fun read(): List<Cookie>? {
        val database = File(context.dataDir, "app_webview/Default/Cookies")
        return try {
            CookieManager.getInstance().flush()
            if (!database.exists()) return emptyList()
            // Without an own handler, Android deletes a database in which it finds a mistake.
            SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READONLY) {}
                .use { it.query("cookies", null, null, null, null, null, null).use(::readRows) }
        } catch (e: Exception) {
            // There may be no WebView on this device, or one that keeps its cookies elsewhere.
            Log.w(TAG, "Could not read the cookies", e)
            null
        }
    }

    private fun readRows(rows: Cursor): List<Cookie> {
        val host = rows.getColumnIndexOrThrow("host_key")
        val name = rows.getColumnIndexOrThrow("name")
        val value = rows.getColumnIndexOrThrow("value")
        val path = rows.getColumnIndexOrThrow("path")
        val isSecure = rows.getColumnIndexOrThrow("is_secure")
        val expires = rows.getColumnIndexOrThrow("expires_utc")
        // Older versions do not have this one.
        val topFrame = rows.getColumnIndex("top_frame_site_key")
        return buildList {
            while (rows.moveToNext()) {
                val cookie =
                    Cookie(
                        host = rows.getString(host),
                        name = rows.getString(name),
                        value = rows.getString(value),
                        path = rows.getString(path),
                        isSecure = rows.getInt(isSecure) == 1,
                        expiresAt = rows.getLong(expires).toUnixTime(),
                    )
                val site = if (topFrame >= 0) rows.getString(topFrame) else ""
                if (cookie.isFor(site)) add(cookie)
            }
        }
    }

    /**
     * A website that is embedded in others can have separate cookies in each of them. They would
     * replace the ones from the website itself.
     */
    private fun Cookie.isFor(topFrameSite: String): Boolean {
        val site = topFrameSite.substringAfter("://")
        return site.isEmpty() || ".${host.removePrefix(".")}".endsWith(".$site")
    }

    /** Chromium counts microseconds since 1601. */
    private fun Long.toUnixTime(): Long? =
        if (this == 0L) null else this / 1_000_000 - SECONDS_FROM_1601_TO_1970

    private companion object {
        const val TAG = "CookieStore"
        const val SECONDS_FROM_1601_TO_1970 = 11_644_473_600L
    }
}
