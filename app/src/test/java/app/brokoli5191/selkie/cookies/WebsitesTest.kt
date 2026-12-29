package app.brokoli5191.selkie.cookies

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.database.FakeCookieProfileDao
import app.brokoli5191.selkie.database.objects.CookieProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WebsitesTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val browser = FakeBrowser(context)
    private val store = CookieStore(context)

    @After fun tearDown() = Dispatchers.resetMain()

    /** With cookies of Instagram, of Patreon and of somebody whom both have embedded. */
    private fun runWebsitesTest(
        vararg onTheList: String,
        test: suspend TestScope.(Websites, FakeCookieProfileDao) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        browser.createDatabase {
            add(".instagram.com", "session", "abc")
            add("www.instagram.com", "theme", "dark")
            add(".patreon.com", "session", "def")
            add(".advertising.com", "id", "ghi")
        }
        val profiles = FakeCookieProfileDao(*onTheList)
        test(Websites(store, profiles), profiles)
    }

    private val instagram = Website("instagram.com", "https://www.instagram.com/")

    @Test
    fun `a website is on the list after somebody has signed in`() =
        runWebsitesTest { websites, profiles ->
            val count = websites.remember(listOf("https://www.instagram.com/login?a=b"))

            assertEquals(1, count)
            assertEquals(listOf("https://www.instagram.com/"), profiles.urls)
        }

    @Test
    fun `a website that has not left a cookie is not worth an entry`() =
        runWebsitesTest { websites, profiles ->
            assertEquals(0, websites.remember(listOf("https://example.com/")))
            assertEquals(0, websites.remember(emptyList()))

            assertEquals(emptyList<String>(), profiles.urls)
        }

    @Test
    fun `whoever signs in again and leaves without a login is told so`() =
        runWebsitesTest { websites, profiles ->
            browser.change { execSQL("UPDATE cookies SET has_expires = 1, expires_utc = 1") }

            assertEquals(0, websites.remember(listOf("https://www.instagram.com/")))
            assertEquals(emptyList<String>(), profiles.urls)
        }

    @Test
    fun `each website is on the list only once`() =
        runWebsitesTest("patreon.com") { websites, profiles ->
            val visited =
                listOf(
                    "https://www.instagram.com/",
                    "https://help.instagram.com/",
                    "https://www.patreon.com/",
                )
            repeat(2) { assertEquals(2, websites.remember(visited)) }

            assertEquals(listOf("patreon.com", "https://www.instagram.com/"), profiles.urls)
        }

    @Test
    fun `the logins of another browser come on top`() =
        runWebsitesTest("https://www.patreon.com/") { websites, profiles ->
            browser.stubborn = setOf("refused")

            val count =
                websites.add(
                    listOf(
                        Cookie(".patreon.com", "session", "new"),
                        Cookie(".example.com", "id", "abc"),
                        Cookie("www.example.com", "theme", "dark"),
                        Cookie(".example.org", "refused", "def"),
                    ),
                )

            assertEquals(2, count)
            assertEquals(
                listOf("https://www.patreon.com/", "https://example.com/"),
                profiles.urls,
            )
            val values = store.export().associate { it.host to it.value }
            assertEquals("new", values[".patreon.com"])
            assertEquals("nobody is signed out", "abc", values[".instagram.com"])
        }

    @Test
    fun `the others stay when one website is removed`() =
        runWebsitesTest("https://www.instagram.com/", "https://www.patreon.com/") { websites, list
            ->
            assertEquals(0, websites.remove(instagram))

            assertEquals(listOf("https://www.patreon.com/"), list.urls)
            assertEquals(
                setOf(".patreon.com", ".advertising.com"),
                store.export().map { it.host }.toSet(),
            )
        }

    // Nobody could see any more that Selkie is still signed in there.
    @Test
    fun `a website stays on the list as long as it has a cookie`() =
        runWebsitesTest("https://www.instagram.com/", "https://www.patreon.com/") { websites, list
            ->
            browser.stubborn = setOf("theme")

            assertEquals(1, websites.remove(instagram))

            assertEquals(2, list.urls.size)
        }

    @Test
    fun `nothing at all stays behind the last website`() =
        runWebsitesTest("https://www.instagram.com/") { websites, profiles ->
            browser.stubborn = setOf("theme")

            assertEquals(0, websites.remove(instagram))

            assertEquals(emptyList<String>(), profiles.urls)
            assertEquals(emptyList<Cookie>(), store.export())
        }

    @Test
    fun `all websites can be removed together`() =
        runWebsitesTest("https://www.instagram.com/", "https://www.patreon.com/") { websites, list
            ->
            websites.removeAll()

            assertEquals(emptyList<String>(), list.urls)
            assertEquals(emptyList<Cookie>(), store.export())
        }

    @Test
    fun `a new list replaces the old one, but nobody is signed out`() =
        runWebsitesTest("https://www.patreon.com/") { websites, _ ->
            assertEquals(listOf("https://www.patreon.com/"), websites.addresses())
            val new = listOf("https://example.com/", "https://www.instagram.com/")

            websites.replaceWith(new + "https://www.instagram.com/login")

            assertEquals(new, websites.addresses())
            assertEquals(4, store.export().size)
        }

    private fun describe(vararg cookies: Cookie, urls: List<String>) =
        describeWebsites(
            profiles = urls.map { CookieProfile(id = 0, url = it, content = "") },
            cookies = cookies.asList(),
            now = 2_000_000,
        )

    @Test
    fun `the list has the names, the cookies and the last visit`() =
        assertEquals(
            listOf(
                Website("instagram.com", "https://www.instagram.com/", 2, 1_500_000),
                Website("patreon.com", "https://patreon.com/", 0, null),
            ),
            describe(
                Cookie(".instagram.com", "session", "abc", usedAt = 1000),
                Cookie("www.instagram.com", "theme", "dark", usedAt = 1500),
                Cookie(".advertising.com", "id", "ghi", usedAt = 1900),
                urls = listOf("patreon.com", "https://www.instagram.com/"),
            ),
        )

    // Chromium deletes them only when it gets to it.
    @Test
    fun `a cookie that has expired is not a login`() =
        assertEquals(
            1,
            describe(
                    Cookie(".instagram.com", "old", "abc", expiresAt = 1999),
                    Cookie(".instagram.com", "new", "abc", expiresAt = 2001),
                    urls = listOf("https://www.instagram.com/"),
                )
                .single()
                .cookieCount,
        )

    @Test
    fun `an entry without an address is left out`() =
        assertEquals(emptyList<Website>(), describe(urls = listOf("", "my account")))
}
