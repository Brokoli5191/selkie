package app.brokoli5191.selkie.cookies

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
class CookieStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = File(context.dataDir, "app_webview/Default/Cookies")
    private val store = CookieStore(context)

    /** The table of Chromium 140. */
    private fun createDatabase(fill: SQLiteDatabase.() -> Unit = {}) {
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

    private fun SQLiteDatabase.add(
        host: String,
        name: String,
        value: String,
        path: String = "/",
        expires: Long = 0,
        isSecure: Boolean = true,
        topFrameSite: String = "",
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
        for (column in
            listOf("creation_utc", "last_access_utc", "has_expires", "is_persistent", "priority") +
                listOf("samesite", "source_scheme", "source_port", "last_update_utc") +
                listOf("source_type", "has_cross_site_ancestor")) {
            row.put(column, 1)
        }
        insertOrThrow("cookies", null, row)
    }

    @Test
    fun `reads what WebView knows about a cookie`() = runTest {
        createDatabase {
            // 2100-01-01 in microseconds since 1601
            add(".example.com", "id", "abc", expires = 15_746_918_400_000_000)
            add("www.example.com", "theme", "", path = "/a", isSecure = false)
        }

        val cookies = store.export()

        assertEquals(
            setOf(
                Cookie(".example.com", "id", "abc", expiresAt = 4_102_444_800),
                Cookie("www.example.com", "theme", "", path = "/a", isSecure = false),
            ),
            cookies.toSet(),
        )
    }

    @Test
    fun `a browser that was never used has no cookies`() = runTest {
        assertEquals(emptyList<Cookie>(), store.export())
        assertFalse("nothing may be created for WebView", database.exists())
    }

    @Test
    fun `a program finds the exported cookies`() = runTest {
        createDatabase { add(".example.com", "id", "abc") }
        val cookies = store.export()

        val content = store.lend { it.readText() }

        assertEquals(cookies.toNetscapeFile(), content)
    }

    @Test
    fun `lends cookies although nobody has exported them yet`() = runTest {
        createDatabase { add(".example.com", "id", "abc") }

        assertTrue("\tid\tabc\n" in store.lend { it.readText() })
    }

    @Test
    fun `what one program writes is not seen by the next`() = runTest {
        createDatabase { add(".example.com", "id", "abc") }
        val first = CompletableDeferred<File>()
        val done = CompletableDeferred<Unit>()
        launch {
            store.lend {
                it.writeText("broken")
                first.complete(it)
                done.await()
            }
        }

        store.lend {
            assertNotEquals(first.await(), it)
            assertTrue("\tid\tabc\n" in it.readText())
        }
        done.complete(Unit)
    }

    @Test
    fun `no copy stays behind`() = runTest {
        var file: File? = null

        store.lend { file = it }
        assertFalse(file!!.exists())

        runCatching {
            store.lend {
                file = it
                throw IOException()
            }
        }
        assertFalse(file!!.exists())
    }

    @Test
    fun `no copy stays behind when a download is canceled`() = runTest {
        val lent = CompletableDeferred<File>()
        val job = launch {
            store.lend {
                lent.complete(it)
                CompletableDeferred<Unit>().await()
            }
        }
        val file = lent.await()
        assertTrue(file.exists())

        job.cancelAndJoin()

        assertFalse(file.exists())
    }

    @Test
    fun `the copies of killed programs can be deleted`() = runTest {
        val killed = File(context.cacheDir, "cookies/old.txt")
        killed.parentFile!!.mkdirs()
        killed.writeText("secret")

        store.deleteOldCopies()

        assertFalse(killed.exists())
        assertTrue(store.lend { it.exists() })
    }

    // The cookies are exported again whenever the user leaves the browser, also during downloads.
    @Test
    fun `an export never leaves a program with half of the cookies`() = runTest {
        createDatabase {
            beginTransaction()
            repeat(2000) { add(".example.com", "cookie$it", "x".repeat(500)) }
            setTransactionSuccessful()
            endTransaction()
        }
        val complete = store.export().toNetscapeFile().length

        val exports = async(Dispatchers.IO) { repeat(20) { store.export() } }
        val lengths = mutableSetOf<Int>()
        while (!exports.isCompleted) {
            lengths += store.lend { it.length().toInt() }
        }

        assertEquals(setOf(complete), lengths)
    }

    @Test
    fun `an unreadable database neither stops anything nor reveals a value`() = runTest {
        createDatabase {
            add(".example.com", "id", "secret")
            execSQL("ALTER TABLE cookies RENAME COLUMN is_secure TO secure")
        }

        assertEquals(emptyList<Cookie>(), store.export())

        val log = ShadowLog.getLogs().joinToString("\n") { "${it.msg} ${it.throwable}" }
        assertFalse("secret" in log)
    }

    // By default Android deletes a database in which it finds a mistake. This one belongs to
    // WebView, which may even be writing to it at this moment.
    @Test
    fun `a damaged database is left alone`() = runTest {
        createDatabase { repeat(100) { add(".example.com", "cookie$it", "x".repeat(500)) } }
        RandomAccessFile(database, "rw").use {
            it.seek(8 * 1024)
            it.write(ByteArray(8 * 1024) { 0x55 })
        }

        store.export()

        assertTrue(database.exists())
    }

    @Test
    fun `the login stays if the database cannot be read any more`() = runTest {
        createDatabase { add(".example.com", "id", "abc") }
        store.export()
        SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("ALTER TABLE cookies RENAME COLUMN is_secure TO secure")
        }

        store.export()

        assertTrue("\tid\tabc\n" in store.lend { it.readText() })
    }

    // A video that is embedded in a blog has cookies that are valid in this blog only.
    @Test
    fun `cookies for a website inside of another one are left out`() = runTest {
        createDatabase {
            add(".video.com", "id", "own")
            add(".video.com", "id", "embedded", topFrameSite = "https://blog.com")
            add("www.video.com", "theme", "dark", topFrameSite = "https://video.com")
        }

        assertEquals(setOf("own", "dark"), store.export().map { it.value }.toSet())
    }

    @Test
    fun `an old database without partitions can be read`() = runTest {
        createDatabase {
            add(".example.com", "id", "abc")
            execSQL("ALTER TABLE cookies RENAME COLUMN top_frame_site_key TO something_else")
        }

        assertEquals(listOf("abc"), store.export().map { it.value })
    }
}
