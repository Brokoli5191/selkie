package app.brokoli5191.selkie.cookies

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.webkit.CookieManager
import android.webkit.RoboCookieManager
import android.webkit.ValueCallback
import android.webkit.WebView
import java.io.File
import okhttp3.OkHttp
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowCookieManager
import org.robolectric.util.ReflectionHelpers

/**
 * What WebView does with cookies. Robolectric keeps them in memory, but Selkie reads them from the
 * database of the browser, so this one changes the database.
 */
class FakeBrowser(context: Context) : RoboCookieManager() {
    val database = File(context.dataDir, "app_webview/Default/Cookies")

    /** The names of cookies that cannot be deleted one by one. */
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

    /** Selkie only sets cookies to get rid of others. */
    override fun setCookie(url: String, value: String) {
        val attributes = value.split("; ")
        check("Expires=Thu, 01 Jan 1970 00:00:00 GMT" in attributes) { "$url has a new cookie" }
        fun attribute(name: String) =
            attributes.find { it.startsWith("$name=") }?.substringAfter('=')
        val name = attributes.first().substringBefore('=')
        val host = attribute("Domain")?.let { ".$it" } ?: url.substringAfter("://")
        if (name in stubborn) return
        change {
            delete(
                "cookies",
                "host_key = ? AND name = ? AND path = ?",
                arrayOf(host, name, attribute("Path")),
            )
        }
    }

    override fun removeAllCookies(callback: ValueCallback<Boolean>?) {
        if (database.exists()) change { delete("cookies", null, null) }
        super.removeAllCookies(callback)
    }

    override fun setAcceptThirdPartyCookies(view: WebView, accepts: Boolean) {
        acceptsThirdParties = accepts
    }
}

/** @param expires in microseconds since 1601, just as [used] */
fun SQLiteDatabase.add(
    host: String,
    name: String,
    value: String,
    path: String = "/",
    expires: Long = 0,
    isSecure: Boolean = true,
    topFrameSite: String = "",
    used: Long = 0,
) {
    val row = ContentValues()
    row.put("host_key", host)
    row.put("name", name)
    row.put("value", value)
    row.put("path", path)
    row.put("expires_utc", expires)
    row.put("is_secure", if (isSecure) 1 else 0)
    row.put("is_httponly", 1)
    row.put("encrypted_value", ByteArray(0))
    row.put("top_frame_site_key", topFrameSite)
    row.put("last_access_utc", used)
    for (column in
        listOf("creation_utc", "has_expires", "is_persistent", "priority", "samesite") +
            listOf("source_scheme", "source_port", "last_update_utc", "source_type") +
            listOf("has_cross_site_ancestor")) {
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
