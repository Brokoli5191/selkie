package app.brokoli5191.selkie.ui.cookies

import android.app.Application
import android.net.Uri
import android.webkit.WebSettings
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.cookies.FakeBrowser
import app.brokoli5191.selkie.cookies.NoBrowser
import app.brokoli5191.selkie.cookies.Website
import app.brokoli5191.selkie.cookies.add
import app.brokoli5191.selkie.database.FakeCookieProfileDao
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.fakeSettings
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CookiesViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val browser = FakeBrowser(context)
    private val settings = fakeSettings()

    @After fun tearDown() = Dispatchers.resetMain()

    private fun runCookiesTest(
        vararg urls: String,
        test: suspend TestScope.(CookiesViewModel) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        browser.createDatabase {
            add(".instagram.com", "session", "abc")
            add(".patreon.com", "session", "def")
        }
        test(
            CookiesViewModel(
                backgroundScope,
                settings,
                CookieStore(context),
                FakeCookieProfileDao(*urls),
            ),
        )
    }

    /** Waits until this is true. */
    private suspend fun CookiesViewModel.stateWhere(condition: (CookiesState) -> Boolean) =
        state.first { it != null && condition(it) }!!

    @Test
    fun `lists the websites with their cookies`() =
        runCookiesTest("https://www.patreon.com/", "https://example.com/") { viewModel ->
            val state = viewModel.stateWhere { true }

            assertTrue(state.hasBrowser)
            assertTrue(state.hasCookies)
            assertEquals(
                listOf(
                    Website("example.com", "https://example.com/", 0),
                    Website("patreon.com", "https://www.patreon.com/", 1),
                ),
                state.websites,
            )
        }

    @Test
    fun `reads the cookies again when somebody comes back`() =
        runCookiesTest("https://www.patreon.com/") { viewModel ->
            viewModel.stateWhere { it.hasCookies }
            browser.change { delete("cookies", null, null) }

            viewModel.onVisible()

            assertFalse(viewModel.stateWhere { !it.hasCookies }.hasCookies)
        }

    @Test
    fun `a website is gone after it was removed`() =
        runCookiesTest("https://www.patreon.com/", "https://www.instagram.com/") { viewModel ->
            val patreon = viewModel.stateWhere { true }.websites.last()

            assertEquals(0, viewModel.remove(patreon))

            val left = viewModel.stateWhere { it.websites.size == 1 }
            assertEquals("instagram.com", left.websites.single().name)
        }

    @Test
    fun `says that cookies are still there`() =
        runCookiesTest("https://www.patreon.com/", "https://www.instagram.com/") { viewModel ->
            browser.stubborn = setOf("session")
            val patreon = viewModel.stateWhere { true }.websites.last()

            assertEquals(1, viewModel.remove(patreon))

            assertEquals(2, viewModel.stateWhere { true }.websites.size)
        }

    @Test
    fun `everything is gone after all websites were removed`() =
        runCookiesTest("https://www.patreon.com/", "https://www.instagram.com/") { viewModel ->
            viewModel.stateWhere { it.hasCookies }

            viewModel.removeAll()

            assertEquals(CookiesState(), viewModel.stateWhere { it.websites.isEmpty() })
        }

    @Test
    fun `knows what the browser calls itself as long as somebody wants to send it`() =
        runCookiesTest { viewModel ->
            val userAgent = WebSettings.getDefaultUserAgent(context)
            assertTrue(userAgent.isNotEmpty())

            viewModel.onVisible()
            assertEquals("", settings[Connection.UserAgent])

            viewModel.sendUserAgent(true)
            assertTrue(settings[Connection.SendUserAgent])
            assertEquals(userAgent, settings.flow(Connection.UserAgent).first { it.isNotEmpty() })

            // It contains a version, which changes with every update.
            settings[Connection.UserAgent] = "old"
            viewModel.onVisible()
            assertEquals(userAgent, settings.flow(Connection.UserAgent).first { it != "old" })

            viewModel.sendUserAgent(false)
            assertFalse(settings[Connection.SendUserAgent])
        }

    @Test
    fun `saves a file for other programs`() = runCookiesTest { viewModel ->
        val document = Uri.parse("content://documents/cookies.txt")
        val saved = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(document, saved)

        assertTrue(viewModel.saveTo(document))

        assertTrue("\tsession\tabc\n" in saved.toString("UTF-8"))
    }

    /** What becomes of a file with this [content]. */
    private suspend fun CookiesViewModel.loadFile(content: String): LoadResult {
        val document = Uri.parse("content://documents/cookies.txt")
        val resolver = shadowOf(context.contentResolver)
        resolver.registerInputStream(document, content.byteInputStream())
        return load(document)
    }

    @Test
    fun `takes over the logins of another browser`() =
        runCookiesTest("https://www.patreon.com/") { viewModel ->
            settings[Connection.Cookies] = false
            viewModel.stateWhere { it.hasCookies }

            val result =
                viewModel.loadFile(
                    "# Netscape HTTP Cookie File\n" +
                        ".example.com\tTRUE\t/\tTRUE\t4102444800\tid\tabc\n" +
                        ".example.com\tTRUE\t/\tTRUE\t1000000000\told\tdef\n" +
                        ".example.org\tTRUE\t/\tTRUE\t1000000000\told\tdef\n",
                )

            assertEquals(LoadResult.Loaded(1), result)
            assertTrue(settings[Connection.Cookies])
            val state = viewModel.stateWhere { it.websites.size == 2 }
            assertEquals(listOf("example.com", "patreon.com"), state.websites.map { it.name })
            assertEquals(1, state.websites.first().cookieCount)
        }

    @Test
    fun `says what is wrong with a file`() = runCookiesTest { viewModel ->
        settings[Connection.Cookies] = false

        assertEquals(LoadResult.Problem.NoCookies, viewModel.loadFile("something else"))
        assertEquals(
            LoadResult.Problem.Expired,
            viewModel.loadFile(".example.com\tTRUE\t/\tTRUE\t1000000000\tid\tabc"),
        )
        browser.stubborn = setOf("id")
        assertEquals(
            LoadResult.Problem.NoCookies,
            viewModel.loadFile(".example.com\tTRUE\t/\tTRUE\t0\tid\tabc"),
        )
        val gone = Uri.parse("content://documents/gone.txt")
        shadowOf(context.contentResolver).registerInputStreamSupplier(gone) {
            throw SecurityException("no access")
        }
        assertEquals(LoadResult.Problem.NotReadable, viewModel.load(gone))

        assertFalse(settings[Connection.Cookies])
    }

    @Test
    fun `takes over logins on a full phone`() = runCookiesTest { viewModel ->
        CookieStore(context).export()
        // Where the new file for the programs would have to be.
        assertTrue(File(context.noBackupFilesDir, "cookies.txt.new/full").mkdirs())

        val result = viewModel.loadFile(".example.com\tTRUE\t/\tTRUE\t0\tid\tabc")

        assertEquals(LoadResult.Loaded(1), result)
    }

    @Test
    @Config(shadows = [NoBrowser::class])
    fun `a device without a WebView is no reason to crash`() =
        runCookiesTest("https://www.patreon.com/") { viewModel ->
            viewModel.onVisible()

            val state = viewModel.stateWhere { true }

            assertFalse(state.hasBrowser)
            assertEquals(1, state.websites.single().cookieCount)
        }
}
