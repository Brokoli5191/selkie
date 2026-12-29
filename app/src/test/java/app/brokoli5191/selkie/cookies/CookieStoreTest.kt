package app.brokoli5191.selkie.cookies

import android.app.Application
import android.net.Uri
import android.webkit.CookieManager
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.storage.FakeSdCard
import app.brokoli5191.selkie.storage.ShadowDocumentsProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CookieStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val browser = FakeBrowser(context)
    private val database = browser.database
    private val store = CookieStore(context)
    private val document = Uri.parse("content://documents/cookies.txt")

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `reads what WebView knows about a cookie`() = runTest {
        browser.createDatabase {
            add(
                ".example.com",
                "id",
                "abc",
                // 2100-01-01 and 2026-01-01 in microseconds since 1601
                expires = 15_746_918_400_000_000,
                used = 13_411_699_200_000_000,
            )
            add("www.example.com", "theme", "", path = "/a", isSecure = false)
        }

        val cookies = store.export()

        assertEquals(
            setOf(
                Cookie(
                    ".example.com",
                    "id",
                    "abc",
                    expiresAt = 4_102_444_800,
                    usedAt = 1_767_225_600,
                ),
                Cookie("www.example.com", "theme", "", path = "/a", isSecure = false),
            ),
            cookies.toSet(),
        )
    }

    /** One for each attribute, and one without any. */
    private val variety =
        listOf(
            Cookie(".example.com", "plain", "a", isSecure = false),
            Cookie("example.com", "host", "b", path = "/login", expiresAt = 4_102_444_800),
            Cookie(".example.com", "script", "c", isHttpOnly = true),
            Cookie(".example.com", "none", "d", sameSite = Cookie.SameSite.None),
            Cookie(".example.com", "lax", "e", sameSite = Cookie.SameSite.Lax),
            Cookie(".example.com", "strict", "f", sameSite = Cookie.SameSite.Strict),
            Cookie(".example.com", "low", "g", priority = Cookie.Priority.Low),
            Cookie(".example.com", "high", "h", priority = Cookie.Priority.High),
            Cookie(".example.com", "parted", "i", isPartitioned = true),
            Cookie(".example.com", "http", "j", isSecure = false, isFromHttp = true),
        )

    /** Without the last use, which no website can set. */
    private suspend fun CookieStore.all() = export().map { it.copy(usedAt = null) }

    @Test
    fun `cookies come back with all of their attributes`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        browser.createDatabase { add(".example.org", "old", "x") }

        assertEquals(emptyList<Cookie>(), store.replaceWith(variety))

        assertEquals(variety.toSet(), store.all().toSet())
        assertEquals(store.export().toNetscapeFile(), store.lend { it.readText() })
    }

    @Test
    fun `knows which cookies the browser has refused`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        browser.createDatabase()
        browser.stubborn = setOf("host", "parted")

        val refused = store.replaceWith(variety)

        assertEquals(listOf("host", "parted"), refused.map { it.name })
        assertEquals((variety - refused.toSet()).toSet(), store.all().toSet())
    }

    @Test
    fun `new cookies are for a browser that nobody has used yet`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))

        store.replaceWith(variety)

        assertEquals(variety.toSet(), store.all().toSet())
    }

    @Test
    @Config(shadows = [NoBrowser::class])
    fun `without a browser nobody is signed out for new cookies`() = runTest {
        browser.createDatabase { add(".example.org", "old", "x") }

        assertEquals(variety, store.replaceWith(variety))

        assertEquals(listOf("old"), store.export().map { it.name })
    }

    @Test
    fun `a browser from years ago does not say everything`() = runTest {
        browser.createDatabase {
            add(".example.com", "id", "abc", isHttpOnly = true, sameSite = 1)
            for (column in listOf("samesite", "priority", "source_scheme", "top_frame_site_key")) {
                execSQL("ALTER TABLE cookies DROP COLUMN $column")
            }
        }

        assertEquals(listOf(Cookie(".example.com", "id", "abc", isHttpOnly = true)), store.all())
    }

    @Test
    fun `a browser that was never used has no cookies`() = runTest {
        assertEquals(emptyList<Cookie>(), store.export())
        assertFalse("nothing may be created for WebView", database.exists())
    }

    @Test
    fun `a program finds the exported cookies`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }
        val cookies = store.export()

        val content = store.lend { it.readText() }

        assertEquals(cookies.toNetscapeFile(), content)
    }

    @Test
    fun `lends cookies although nobody has exported them yet`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }

        assertTrue("\tid\tabc\n" in store.lend { it.readText() })
    }

    @Test
    fun `what one program writes is not seen by the next`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }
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
        browser.createDatabase {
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
        browser.createDatabase {
            add(".example.com", "id", "secret")
            execSQL("ALTER TABLE cookies RENAME COLUMN expires_utc TO expires")
        }

        assertEquals(emptyList<Cookie>(), store.export())

        val log = ShadowLog.getLogs().joinToString("\n") { "${it.msg} ${it.throwable}" }
        assertFalse("secret" in log)
    }

    // By default Android deletes a database in which it finds a mistake. This one belongs to
    // WebView, which may even be writing to it at this moment.
    @Test
    fun `a damaged database is left alone`() = runTest {
        browser.createDatabase { repeat(100) { add(".example.com", "cookie$it", "x".repeat(500)) } }
        RandomAccessFile(database, "rw").use {
            it.seek(8 * 1024)
            it.write(ByteArray(8 * 1024) { 0x55 })
        }

        store.export()

        assertTrue(database.exists())
    }

    @Test
    fun `the login stays if the database cannot be read any more`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }
        store.export()
        browser.change { execSQL("ALTER TABLE cookies RENAME COLUMN expires_utc TO expires") }

        store.export()

        assertTrue("\tid\tabc\n" in store.lend { it.readText() })
    }

    @Test
    fun `finds the cookies of the browser on phones of Huawei`() = runTest {
        val huawei = FakeBrowser(context, "app_hws_webview/Default/Cookies")
        huawei.createDatabase { add(".example.com", "id", "abc") }

        assertEquals(listOf(Cookie(".example.com", "id", "abc")), store.export())
    }

    @Test
    fun `takes the browser that was used last`() = runTest {
        browser.createDatabase { add(".example.com", "id", "old") }
        val new = FakeBrowser(context, "app_webview/Default/Network/Cookies")
        new.createDatabase { add(".example.com", "id", "new") }
        database.setLastModified(1_000_000)
        assertEquals(listOf("new"), store.export().map { it.value })

        new.database.setLastModified(1_000_000)
        database.setLastModified(2_000_000)
        assertEquals(listOf("old"), store.export().map { it.value })
    }

    /** A browser that keeps its cookies where nobody would look for them. */
    private fun hiddenBrowser() = FakeBrowser(context, "app_browser/cookies.db")

    @Test
    fun `asks the browser if nobody knows where its cookies are`() = runTest {
        val hidden = hiddenBrowser()
        hidden.createDatabase {
            add(".example.com", "id", "abc")
            add("www.example.com", "theme", "dark")
            add("forum.example.org", "session", "def", path = "/board/", isSecure = false)
            add(".example.net", "id", "ghi")
        }
        val visited =
            listOf("https://www.example.com/login?a=b", "https://forum.example.org/board/login.php")

        val cookies = store.export(visited)

        val expected =
            setOf(
                Cookie(".example.com", "id", "abc"),
                Cookie("www.example.com", "theme", "dark"),
                Cookie("forum.example.org", "session", "def", path = "/board/"),
            )
        assertEquals(expected, cookies.toSet())
        assertEquals("they stay known", expected, store.export().toSet())

        hidden.change { delete("cookies", "name = 'id'", null) }
        assertEquals(setOf("theme", "session"), store.export().map { it.name }.toSet())
    }

    @Test
    fun `a folder of a website can have another cookie of the same name`() = runTest {
        hiddenBrowser().createDatabase {
            add(".example.com", "id", "abc")
            add("www.example.com", "id", "def", path = "/account")
        }

        val cookies = store.export(listOf("https://www.example.com/account/settings"))

        assertEquals(
            setOf(
                Cookie(".example.com", "id", "abc"),
                Cookie("www.example.com", "id", "def", path = "/account"),
            ),
            cookies.toSet(),
        )
    }

    @Test
    fun `asks the browser for cookies that are encrypted in its database`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }
        browser.change { execSQL("UPDATE cookies SET encrypted_value = x'0102'") }

        assertEquals(
            listOf(Cookie(".example.com", "id", "abc")),
            store.export(listOf("https://example.com/")),
        )
    }

    @Test
    fun `a website can be removed from a browser that has to be asked`() = runTest {
        hiddenBrowser().createDatabase {
            add(".example.com", "id", "abc")
            add("www.example.com", "theme", "dark", path = "/a")
            add(".example.org", "id", "def")
        }
        store.export(listOf("https://www.example.com/a/b", "https://example.org/"))

        assertEquals(0, store.remove("example.com"))

        assertEquals(listOf("def"), store.export().map { it.value })
        assertFalse(CookieManager.getInstance().getCookie("https://www.example.com/a/b") != null)
    }

    @Test
    fun `cookies from a backup are known to a browser that has to be asked`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        hiddenBrowser()
        val cookies =
            listOf(
                Cookie(".example.com", "id", "abc", expiresAt = 4_102_444_800, isHttpOnly = true),
                Cookie("www.example.com", "theme", "dark", path = "/a"),
            )

        assertEquals(emptyList<Cookie>(), store.replaceWith(cookies))

        val lent = store.lend { it.readText() }
        assertTrue(".example.com\tTRUE\t/\tTRUE\t4102444800\tid\tabc\n" in lent)
        assertTrue("www.example.com\tFALSE\t/a\tTRUE\t0\ttheme\tdark\n" in lent)
    }

    // A video that is embedded in a blog has cookies that are valid in this blog only.
    @Test
    fun `cookies for a website inside of another one are left out`() = runTest {
        browser.createDatabase {
            add(".video.com", "id", "own")
            add(".video.com", "id", "embedded", topFrameSite = "https://blog.com")
            add("www.video.com", "theme", "dark", topFrameSite = "https://video.com")
        }

        assertEquals(setOf("own", "dark"), store.export().map { it.value }.toSet())
    }

    @Test
    fun `an old database without partitions can be read`() = runTest {
        browser.createDatabase {
            add(".example.com", "id", "abc")
            execSQL("ALTER TABLE cookies RENAME COLUMN top_frame_site_key TO something_else")
        }

        assertEquals(listOf("abc"), store.export().map { it.value })
    }

    @Test
    fun `removing a website deletes its cookies and no others`() = runTest {
        browser.createDatabase {
            add(".example.com", "id", "abc")
            add("www.example.com", "theme", "dark", path = "/a", isSecure = false)
            add(".example.org", "id", "def")
        }

        assertEquals(0, store.remove("example.com"))

        assertEquals(listOf("def"), store.export().map { it.value })
        assertFalse("abc" in store.lend { it.readText() })
    }

    /** What yt-dlp has said about a video, with the cookies that belong to it. */
    private fun rememberAnswer(): File {
        val answer = File(MediaLookup.folderIn(context), "1.json")
        answer.parentFile!!.mkdirs()
        answer.writeText("secret")
        return answer
    }

    @Test
    fun `removed cookies are not in the answers of yt-dlp either`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        browser.createDatabase { add(".example.com", "id", "abc") }

        val old = rememberAnswer()
        store.remove("example.com")
        assertFalse(old.exists())

        val new = rememberAnswer()
        store.clear()
        assertFalse(new.exists())
    }

    @Test
    fun `says how many cookies could not be deleted`() = runTest {
        browser.createDatabase {
            add(".example.com", "id", "abc")
            add(".example.com", "fixed", "def")
        }
        browser.stubborn = setOf("fixed")

        assertEquals(1, store.remove("example.com"))
    }

    @Test
    fun `nothing is left after clearing`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        browser.createDatabase { add(".example.com", "id", "abc") }
        browser.stubborn = setOf("id")
        store.export()

        store.clear()

        assertEquals(emptyList<Cookie>(), store.export())
        assertFalse("abc" in store.lend { it.readText() })
    }

    @Test
    fun `a full phone neither stops the browser nor keeps a login that is gone`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        browser.createDatabase {
            add(".example.com", "id", "abc")
            add(".example.org", "id", "def")
        }
        store.export()
        // Where the new file would have to be.
        val obstacle = File(context.noBackupFilesDir, "cookies.txt.new/full")
        assertTrue(obstacle.mkdirs())

        assertEquals(0, store.remove("example.com"))
        assertEquals(listOf(".example.org"), store.export().map(Cookie::host))
        assertThrows(IOException::class.java) { runBlocking { store.lend { it.readText() } } }

        obstacle.parentFile!!.deleteRecursively()
        assertFalse("abc" in store.lend { it.readText() })
        assertTrue("def" in store.lend { it.readText() })
    }

    // Without its database, the browser is only asked about cookies that are in the file.
    @Test
    fun `a full phone does not forget the logins of a browser that has to be asked`() = runTest {
        hiddenBrowser().createDatabase { add(".example.com", "id", "abc") }
        store.export(listOf("https://www.example.com/"))
        val obstacle = File(context.noBackupFilesDir, "cookies.txt.new/full")
        assertTrue(obstacle.mkdirs())

        store.export()

        obstacle.parentFile!!.deleteRecursively()
        assertEquals(listOf("abc"), store.export().map { it.value })
    }

    @Test
    @Config(shadows = [NoBrowser::class])
    fun `everything can be deleted without a WebView, but not a single website`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }
        assertFalse(store.hasBrowser())

        assertEquals(1, store.remove("example.com"))

        store.clear()

        assertFalse(database.exists())
        assertFalse("abc" in store.lend { it.readText() })
    }

    @Test
    fun `saves the cookies for other programs`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }
        val saved = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(document, saved)

        assertTrue(store.saveTo(document))

        assertEquals(store.export().toNetscapeFile(), saved.toString("UTF-8"))
    }

    @Test
    fun `reads the file of another browser`() = runTest {
        val file = "# Netscape HTTP Cookie File\r\n.example.com\tTRUE\t/\tTRUE\t0\tid\tabc\r\n"
        shadowOf(context.contentResolver).registerInputStream(document, file.byteInputStream())

        assertEquals(listOf(Cookie(".example.com", "id", "abc")), store.readFrom(document))
    }

    // Somebody can pick a film by accident.
    @Test
    fun `there are no cookies in something else`() = runTest {
        val resolver = shadowOf(context.contentResolver)
        resolver.registerInputStream(document, ByteArray(9 shl 20).inputStream())
        assertEquals(emptyList<Cookie>(), store.readFrom(document))

        resolver.registerInputStream(document, """[{"name":"id"}]""".byteInputStream())
        assertEquals(emptyList<Cookie>(), store.readFrom(document))
    }

    @Test
    fun `a file that cannot be read is something else than one without cookies`() = runTest {
        shadowOf(context.contentResolver).registerInputStreamSupplier(document) {
            throw SecurityException("no access")
        }

        assertNull(store.readFrom(document))
    }

    // It would look like a login to whoever gets it.
    @Test
    fun `an empty file is never saved`() = runTest {
        val saved = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(document, saved)

        assertFalse(store.saveTo(document))

        assertEquals(0, saved.size())
    }

    @Test
    fun `says so if the cookies could not be saved`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }
        shadowOf(context.contentResolver).registerOutputStreamSupplier(document) {
            throw SecurityException("no access")
        }

        assertFalse(store.saveTo(document))
    }

    @get:Rule val folder = TemporaryFolder()

    // Some of them can be in there, and nobody would look for them.
    @Test
    @Config(shadows = [ShadowDocumentsProvider::class])
    fun `nothing is left of a file that could not be written`() = runTest {
        browser.createDatabase { add(".example.com", "id", "abc") }
        val place = FakeSdCard.insert(folder.root)
        val file = place.newDocument("cookies.txt")
        place.redirect = { File(folder.root, "missing/${it.name}") }

        assertFalse(store.saveTo(file))

        assertEquals(emptySet<String>(), place.paths())
    }
}
