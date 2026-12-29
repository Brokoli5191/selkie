package app.brokoli5191.selkie.cookies

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import app.brokoli5191.selkie.backup.readUpTo
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.storage.writeAtomically
import java.io.File
import java.io.IOException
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

    /** Where WebView keeps everything. On some phones of Huawei, it is `app_hws_webview`. */
    private val browserFolders: List<File>
        get() = context.dataDir.listFiles().orEmpty().filter { BROWSER_FOLDER.matches(it.name) }

    private val allCopies = File(context.cacheDir, "cookies")

    /** yt-dlp puts the cookies into what it says about a video, and takes them from there again. */
    private val answers = MediaLookup.folderIn(context)

    /** Every start of the app has its own folder. What is in the others is not used any more. */
    private val copies = File(allCopies, UUID.randomUUID().toString())

    /**
     * Brings the file for the other programs up to date. If the cookies cannot be read, the file
     * stays as it is, so that nobody is logged out by that.
     *
     * @param visited where somebody has just been in the browser. Without its database, this is the
     *   only way to find new cookies.
     * @return the cookies, or an empty list if they cannot be read
     */
    suspend fun export(visited: Collection<String> = emptyList()): List<Cookie> =
        withContext(Dispatchers.IO) {
            writing.withLock {
                val cookies = read() ?: ask(visited)
                if (cookies != null || !file.exists()) writeOrDelete(cookies.orEmpty())
                cookies.orEmpty()
            }
        }

    /**
     * Whether this device has a WebView. It can be missing or turned off, and while it is updated
     * there is none for a moment.
     */
    suspend fun hasBrowser(): Boolean = withContext(Dispatchers.IO) { cookieManager() != null }

    /** What the browser calls itself, or null if there is none. */
    suspend fun userAgent(): String? =
        withContext(Dispatchers.IO) {
            runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
        }

    /** Signs out everywhere and deletes whatever else the websites have stored in the browser. */
    suspend fun clear() {
        if (hasBrowser()) {
            withContext(Dispatchers.Main) {
                WebStorage.getInstance().deleteAllData()
                // Only a view can empty the cache.
                WebView(context).run {
                    clearCache(true)
                    destroy()
                }
                suspendCancellableCoroutine<Unit> { continuation ->
                    CookieManager.getInstance().removeAllCookies { continuation.resume(Unit) }
                }
            }
        } else {
            withContext(Dispatchers.IO) { browserFolders.forEach(File::deleteRecursively) }
        }
        withContext(Dispatchers.IO) {
            writing.withLock { writeOrDelete(emptyList()) }
            answers.deleteRecursively()
        }
    }

    /**
     * Signs out of one website.
     *
     * @param website see [websiteOf]
     * @return how many of its cookies are still there. Without a browser that is all of them.
     */
    suspend fun remove(website: String): Int =
        withContext(Dispatchers.IO) {
            fun List<Cookie>.own() = filter { websiteOf(it.host) == website }
            val manager = cookieManager()
            if (manager != null) {
                export().own().flatMap(Cookie::deletions).forEach { (address, cookie) ->
                    manager.setCookie(address, cookie)
                }
            }
            answers.deleteRecursively()
            export().own().size
        }

    /**
     * Signs out everywhere and takes over these [cookies] instead.
     *
     * @return those that the browser has not taken. Without a browser that is all of them, and
     *   nothing has changed.
     */
    suspend fun replaceWith(cookies: List<Cookie>): List<Cookie> {
        if (!hasBrowser()) return cookies
        clear()
        add(cookies)
        val taken = export().mapTo(hashSetOf(), ::placeOf)
        return cookies.filter { placeOf(it) !in taken }
    }

    /** Gives these [cookies] to the browser, as if their websites had sent them. */
    suspend fun add(cookies: List<Cookie>) {
        withContext(Dispatchers.IO) {
            val manager = cookieManager() ?: return@withContext
            for (cookie in cookies) {
                val (address, header) = cookie.origin()
                manager.setCookie(address, header)
            }
            // Without its database, the browser is only asked about cookies that are known.
            writing.withLock { writeOrDelete((cookies + known()).distinctBy(::placeOf)) }
        }
    }

    /** There can only be one cookie with the same three. */
    private fun placeOf(cookie: Cookie) = Triple(cookie.host, cookie.name, cookie.path)

    /**
     * Writes the cookies to a file outside of Selkie, for other programs.
     *
     * @return whether that has worked
     */
    suspend fun saveTo(document: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val cookies = export()
            // An empty file would only look like a login.
            if (cookies.isEmpty()) return@withContext false
            try {
                // The file can be there already, and nothing of it may stay behind the cookies.
                val stream = context.contentResolver.openOutputStream(document, "wt")
                stream?.use { it.write(cookies.toNetscapeFile().toByteArray()) } != null
            } catch (e: Exception) {
                // Each app that offers places for files has its own way to fail.
                Log.w(TAG, "Could not save the cookies", e)
                // Some of them can be in there already, and nobody would know.
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, document) }
                    .onFailure { Log.w(TAG, "Could not delete the unfinished file", it) }
                false
            }
        }

    /**
     * Reads a file that another browser has written, usually with an extension.
     *
     * @return the cookies in it, or null if the file cannot be read
     */
    suspend fun readFrom(document: Uri): List<Cookie>? =
        withContext(Dispatchers.IO) {
            try {
                val stream = context.contentResolver.openInputStream(document)
                stream
                    ?.use { it.readUpTo(MAX_FILE_SIZE) ?: ByteArray(0) }
                    ?.let {
                        cookiesIn(it.decodeToString())
                    }
            } catch (e: Exception) {
                Log.w(TAG, "Could not read the file with cookies", e)
                null
            }
        }

    private fun write(cookies: List<Cookie>) = file.writeAtomically(cookies.toNetscapeFile())

    /**
     * On a full phone, the file stays as it was. But no login at all is better than one that
     * somebody has signed out of.
     */
    private fun writeOrDelete(cookies: List<Cookie>) {
        try {
            write(cookies)
        } catch (e: IOException) {
            Log.w(TAG, "Could not write the cookies", e)
            val places = cookies.mapTo(hashSetOf(), ::placeOf)
            if (known().any { placeOf(it) !in places }) file.delete()
        }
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
                writing.withLock { if (!file.exists()) write(read().orEmpty()) }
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
        return try {
            // Without a browser there is nothing new that it could write down.
            val manager = cookieManager()
            manager?.flush()
            val database = findDatabase()
            // If the browser has cookies all the same, they are somewhere else.
            if (database == null) return if (manager?.hasCookies() == true) null else emptyList()
            // Without an own handler, Android deletes a database in which it finds a mistake.
            SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READONLY) {}
                .use { it.query("cookies", null, null, null, null, null, null).use(::readRows) }
        } catch (e: Exception) {
            // Other versions of WebView may have another table.
            Log.w(TAG, "Could not read the cookies", e)
            null
        }
    }

    /** The one that was used last, if the phone has got another WebView meanwhile. */
    private fun findDatabase(): File? =
        browserFolders
            .flatMap { folder -> DATABASES.map { File(folder, it) } }
            .filter(File::isFile)
            .maxByOrNull(File::lastModified)

    /**
     * Asks the browser about the cookies from before and about those of the [visited] addresses.
     */
    private fun ask(visited: Collection<String>): List<Cookie>? {
        val manager = cookieManager() ?: return null
        val stillThere =
            known().mapNotNull { cookie ->
                val value = manager.cookiesAt(cookie.origin().first + cookie.path)[cookie.name]
                value?.let { cookie.copy(value = it) }
            }
        return (stillThere + visited.flatMap(manager::cookiesFor)).distinctBy(::placeOf)
    }

    /** What the other programs have got the last time. */
    private fun known(): List<Cookie> =
        if (file.exists()) cookiesIn(file.readText()) else emptyList()

    /** Android has a different exception for each reason why there is no WebView. */
    private fun cookieManager(): CookieManager? =
        runCatching(CookieManager::getInstance).getOrNull()

    private fun readRows(rows: Cursor): List<Cookie> {
        val host = rows.getColumnIndexOrThrow("host_key")
        val name = rows.getColumnIndexOrThrow("name")
        val value = rows.getColumnIndexOrThrow("value")
        val encrypted = rows.getColumnIndex("encrypted_value")
        val path = rows.getColumnIndexOrThrow("path")
        val isSecure = rows.getColumnIndexOrThrow("is_secure")
        val expires = rows.getColumnIndexOrThrow("expires_utc")
        // Not every version has all of these.
        val used = rows.getColumnIndex("last_access_utc")
        val topFrame = rows.getColumnIndex("top_frame_site_key")
        val isHttpOnly = rows.getColumnIndex("is_httponly")
        val sameSite = rows.getColumnIndex("samesite")
        val priority = rows.getColumnIndex("priority")
        val scheme = rows.getColumnIndex("source_scheme")
        fun number(column: Int, otherwise: Int) =
            if (column >= 0) rows.getInt(column) else otherwise
        return buildList {
            while (rows.moveToNext()) {
                val isEncrypted = encrypted >= 0 && rows.getBlob(encrypted)?.isNotEmpty() == true
                check(!isEncrypted) { "This browser encrypts its cookies" }
                val site = if (topFrame >= 0) rows.getString(topFrame) else ""
                val cookie =
                    Cookie(
                        host = rows.getString(host),
                        name = rows.getString(name),
                        value = rows.getString(value),
                        path = rows.getString(path),
                        isSecure = rows.getInt(isSecure) == 1,
                        expiresAt = rows.getLong(expires).toUnixTime(),
                        usedAt = if (used >= 0) rows.getLong(used).toUnixTime() else null,
                        isHttpOnly = number(isHttpOnly, 0) == 1,
                        sameSite = Cookie.SameSite.entries.getOrNull(number(sameSite, -1)),
                        priority =
                            Cookie.Priority.entries.getOrNull(number(priority, 1))
                                ?: Cookie.Priority.Medium,
                        isPartitioned = site.isNotEmpty(),
                        isFromHttp = number(scheme, 0) == NOT_ENCRYPTED,
                    )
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

        /** Android puts "app_" in front of the name that WebView has for its folder. */
        val BROWSER_FOLDER = Regex("""app_(\w+_)?webview.*""")

        /** Where the cookies can be in there. WebView has moved them before. */
        val DATABASES = listOf("Default/Cookies", "Default/Network/Cookies", "Cookies")

        /** In bytes. A browser with a few thousand cookies has less than one megabyte of them. */
        const val MAX_FILE_SIZE = 8 shl 20
        const val SECONDS_FROM_1601_TO_1970 = 11_644_473_600L

        /** What Chromium writes for a cookie from a page without encryption. */
        const val NOT_ENCRYPTED = 1
    }
}
