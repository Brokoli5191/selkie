package app.brokoli5191.selkie.cookies

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.webkit.CookieManager
import android.webkit.RoboCookieManager
import android.webkit.ValueCallback
import android.webkit.WebView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttp
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowCookieManager
import org.robolectric.util.ReflectionHelpers

/**
 * What WebView does with cookies. Robolectric keeps them in memory, but Selkie reads them from the
 * database of the browser, so this one changes the database.
 *
 * @param place where the database is
 */
class FakeBrowser(context: Context, place: String = "app_webview/Default/Cookies") :
    RoboCookieManager() {
    val database = File(context.dataDir, place)

    /** The names of cookies that nobody can set or delete one by one. */
    var stubborn = emptySet<String>()

    var acceptsThirdParties = false
        private set

    init {
        ReflectionHelpers.setStaticField(ShadowCookieManager::class.java, "cookieManager", this)
        // App Startup does this on a phone. It is for the list of public suffixes.
        OkHttp.initialize(context)
    }

    /** With the table of Chromium 140. */
    fun createDatabase(fill: SQLiteDatabase.() -> Unit = {}) {
        database.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(database, null).use {
            it.execSQL(
                "CREATE TABLE cookies(creation_utc INTEGER NOT NULL,host_key TEXT NOT NULL," +
                    "top_frame_site_key TEXT NOT NULL,name TEXT NOT NULL,value TEXT NOT NULL," +
                    "encrypted_value BLOB NOT NULL,path TEXT NOT NULL,expires_utc INTEGER NOT NULL," +
                    "is_secure INTEGER NOT NULL,is_httponly INTEGER NOT NULL," +
                    "last_access_utc INTEGER NOT NULL,has_expires INTEGER NOT NULL," +
                    "is_persistent INTEGER NOT NULL,priority INTEGER NOT NULL," +
                    "samesite INTEGER NOT NULL,source_scheme INTEGER NOT NULL," +
                    "source_port INTEGER NOT NULL,last_update_utc INTEGER NOT NULL," +
                    "source_type INTEGER NOT NULL,has_cross_site_ancestor INTEGER NOT NULL)",
            )
            it.fill()
        }
    }

    fun change(change: SQLiteDatabase.() -> Unit) =
        SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.change()
        }

    /** Takes the place of the cookie before. If it has expired, that one is just gone. */
    override fun setCookie(url: String, value: String) {
        val attributes = value.split("; ")
        fun attribute(name: String) =
            attributes.find { it.startsWith("$name=") }?.substringAfter('=')
        val name = attributes.first().substringBefore('=')
        val host = attribute("Domain")?.let { ".$it" } ?: url.substringAfter("://")
        val path = attribute("Path")!!
        val expires = attribute("Expires")?.let { DATE.parse(it)!!.time }
        val isEncrypted = url.startsWith("https://")
        if (name in stubborn || "Secure" in attributes && !isEncrypted) return
        if (!database.exists()) createDatabase()
        change {
            delete(
                "cookies",
                "host_key = ? AND name = ? AND path = ?",
                arrayOf(host, name, path),
            )
            if (expires == null || expires > System.currentTimeMillis()) {
                add(
                    host,
                    name,
                    attributes.first().substringAfter('='),
                    path,
                    expires = expires?.let { (it + MILLISECONDS_FROM_1601_TO_1970) * 1000 } ?: 0,
                    isSecure = "Secure" in attributes,
                    topFrameSite = if ("Partitioned" in attributes) url else "",
                    isHttpOnly = "HttpOnly" in attributes,
                    sameSite = listOf("None", "Lax", "Strict").indexOf(attribute("SameSite")),
                    priority = listOf("Low", "Medium", "High").indexOf(attribute("Priority")),
                    sourceScheme = if (isEncrypted) 2 else 1,
                )
            }
        }
    }

    /** Those with the longest path come first. */
    override fun getCookie(url: String): String? {
        val address = url.toHttpUrl()
        val path = address.encodedPath
        val found = mutableListOf<Pair<String, String>>()
        read { row ->
            val host = row.getString(0)
            val folder = row.getString(1)
            val isForHost =
                address.host == host.removePrefix(".") ||
                    host.startsWith('.') && address.host.endsWith(host)
            val isForPath = path == folder || path.startsWith("${folder.removeSuffix("/")}/")
            val isAllowed = address.isHttps || row.getInt(4) == 0
            if (isForHost && isForPath && isAllowed) {
                found += folder to "${row.getString(2)}=${row.getString(3)}"
            }
        }
        return found
            .sortedByDescending { it.first.length }
            .joinToString("; ") { it.second }
            .ifEmpty { null }
    }

    override fun hasCookies(): Boolean {
        var count = 0
        read { count++ }
        return count > 0
    }

    private fun read(row: (Cursor) -> Unit) {
        if (!database.exists()) return
        change {
            rawQuery("SELECT host_key, path, name, value, is_secure FROM cookies", null).use {
                while (it.moveToNext()) row(it)
            }
        }
    }

    override fun removeAllCookies(callback: ValueCallback<Boolean>?) {
        if (database.exists()) change { delete("cookies", null, null) }
        super.removeAllCookies(callback)
    }

    override fun setAcceptThirdPartyCookies(view: WebView, accepts: Boolean) {
        acceptsThirdParties = accepts
    }

    private companion object {
        val DATE =
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
            }
        const val MILLISECONDS_FROM_1601_TO_1970 = 11_644_473_600_000
    }
}

/**
 * @param expires in microseconds since 1601, just as [used]
 * @param sameSite 0 for None, 1 for Lax, 2 for Strict
 * @param priority from 0 to 2
 * @param sourceScheme 1 for http, 2 for https
 */
fun SQLiteDatabase.add(
    host: String,
    name: String,
    value: String,
    path: String = "/",
    expires: Long = 0,
    isSecure: Boolean = true,
    topFrameSite: String = "",
    used: Long = 0,
    isHttpOnly: Boolean = false,
    sameSite: Int = -1,
    priority: Int = 1,
    sourceScheme: Int = 2,
) {
    val row = ContentValues()
    row.put("host_key", host)
    row.put("name", name)
    row.put("value", value)
    row.put("path", path)
    row.put("expires_utc", expires)
    row.put("is_secure", if (isSecure) 1 else 0)
    row.put("is_httponly", if (isHttpOnly) 1 else 0)
    row.put("samesite", sameSite)
    row.put("priority", priority)
    row.put("source_scheme", sourceScheme)
    row.put("encrypted_value", ByteArray(0))
    row.put("top_frame_site_key", topFrameSite)
    row.put("last_access_utc", used)
    for (column in
        listOf("creation_utc", "has_expires", "is_persistent", "source_port") +
            listOf("last_update_utc", "source_type", "has_cross_site_ancestor")) {
        row.put(column, 1)
    }
    insertOrThrow("cookies", null, row)
}

/** WebView on a device where it is missing. Use it with `@Config(shadows = [NoBrowser::class])`. */
@Implements(CookieManager::class)
class NoBrowser {
    companion object {
        @JvmStatic
        @Implementation
        fun getInstance(): CookieManager =
            throw RuntimeException("Failed to load WebView provider: No WebView installed")
    }
}
