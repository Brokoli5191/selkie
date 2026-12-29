package app.brokoli5191.selkie.ui.cookies

import android.webkit.WebViewClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageStateTest {
    private val login = "https://www.instagram.com/accounts/login/?next=%2F"
    private val home = "https://www.instagram.com/"
    private val opened = PageState(home).started().arrived(home, false).shown().finished()

    @Test
    fun `the bar shows whose page it is and nothing else`() {
        assertEquals("www.instagram.com", PageState(login).host)
        // A name in front of the host and letters that only look like others are old tricks.
        assertEquals("example.com", PageState("https://instagram.com@example.com/").host)
        assertEquals("xn--instgram-46g.com", PageState("https://inst\u0430gram.com/").host)
    }

    @Test
    fun `a page appears when it has drawn something`() {
        val asked = PageState(login)
        assertEquals(0f, asked.progress)
        assertFalse(asked.isVisible)

        val loading = asked.loading(40).started().arrived(login, hasHistory = false)
        assertEquals(0.4f, loading.progress)
        assertFalse(loading.isVisible)

        assertTrue(loading.shown().isVisible)
        assertNull(loading.shown().loading(100).progress)
    }

    // Otherwise the bar would show nothing but a loading line forever.
    @Test
    fun `a page that stays empty is finished as well`() {
        val finished = PageState(login).started().finished()

        assertTrue(finished.isVisible)
        assertNull(finished.progress)
    }

    @Test
    fun `the lock is only there for a page that has come with encryption`() {
        assertEquals(PageConnection.Secure, opened.connection)
        assertEquals(PageConnection.NotSecure, PageState("http://example.com/").connection)
        assertEquals(PageConnection.NotSecure, opened.refused(login).connection)
        assertNull(opened.failed(login, PageProblem.Offline).connection)
    }

    @Test
    fun `an error message of the browser is never in view`() {
        val failed =
            opened
                .started()
                .failed(login, PageProblem.Offline)
                // This is the error message.
                .arrived(login, hasHistory = true)
                .shown()
                .finished()

        assertEquals(PageProblem.Offline, failed.problem)
        assertFalse(failed.isVisible)
        assertEquals(login, failed.address)
    }

    @Test
    fun `the page can be tried again`() {
        val again = opened.failed(login, PageProblem.Offline).retried()

        assertNull(again.problem)
        assertEquals(0f, again.progress)
        assertFalse("there is nothing to look at yet", again.isVisible)
    }

    @Test
    fun `the page before a refused one is still there`() {
        val refused = opened.refused("https://example.com/")
        assertTrue(refused.canGoBack)
        assertEquals("example.com", refused.host)
        // Android reports the same more than once.
        assertEquals(refused, refused.refused("https://example.com/"))

        assertEquals(opened, refused.returned())
    }

    @Test
    fun `there is no way back from a first page that was refused`() {
        val refused = PageState(home).refused(home)

        assertFalse(refused.canGoBack)
        assertEquals(refused, refused.returned())
    }

    @Test
    fun `going back is possible as long as there is a history`() {
        assertFalse(opened.canGoBack)
        assertTrue(opened.arrived(login, hasHistory = true).canGoBack)
    }

    @Test
    fun `a website that always leads back to an address without encryption is refused`() {
        val secure = "https://example.com/"
        val first = opened.upgraded(secure, isTap = true)
        assertNull(first.problem)
        // The first address ends without a page of its own.
        assertEquals(first, first.finished())

        val second = first.started().upgraded(secure, isTap = true)
        assertEquals(PageProblem.NotSecure, second.problem)
        assertEquals(home, second.returned().address)
    }

    @Test
    fun `many links without encryption are no problem one after the other`() {
        val secure = "https://example.com/"
        val visited =
            opened
                .upgraded(secure, isTap = true)
                .arrived(secure, hasHistory = true)
                .shown()
                .finished()

        assertNull(visited.upgraded(secure, isTap = true).problem)
    }

    @Test
    fun `a page that has arrived cannot lead back there by itself`() {
        val secure = "https://example.com/"
        val visited =
            opened
                .upgraded(secure, isTap = false)
                .arrived(secure, hasHistory = true)
                .shown()
                .finished()

        assertEquals(PageProblem.NotSecure, visited.upgraded(secure, isTap = false).problem)
    }

    // For example about:blank, before the website fills it.
    @Test
    fun `a new window belongs to the website that has opened it`() {
        val window = PageState(home).arrived("about:blank", hasHistory = false)

        assertEquals("www.instagram.com", window.host)
        assertEquals(PageConnection.Secure, window.connection)
    }

    @Test
    fun `problems have names that people understand`() {
        val problems =
            mapOf(
                PageProblem.Offline to problemOf(-2, "net::ERR_INTERNET_DISCONNECTED"),
                PageProblem.NotFound to
                    problemOf(WebViewClient.ERROR_HOST_LOOKUP, "net::ERR_NAME_NOT_RESOLVED"),
                PageProblem.NotSecure to
                    problemOf(WebViewClient.ERROR_UNKNOWN, "net::ERR_CLEARTEXT_NOT_PERMITTED"),
                PageProblem.NotLoaded to
                    problemOf(WebViewClient.ERROR_CONNECT, "net::ERR_CONNECTION_REFUSED"),
            )

        assertEquals(problems.keys.toList(), problems.values.toList())
        assertEquals(
            PageProblem.NotSecure,
            problemOf(WebViewClient.ERROR_FAILED_SSL_HANDSHAKE, "net::ERR_SSL_PROTOCOL_ERROR"),
        )
    }

    private fun target(link: String, fallback: String? = null) = targetOf(link) { fallback }

    @Test
    fun `only websites are opened`() {
        assertEquals(LinkTarget.Page(login), target(login))
        for (link in
            listOf(
                "file:///data/data/app/databases/secret",
                "content://com.example.files/1",
                "javascript:alert(1)",
                "data:text/html,hello",
                "about:blank",
                "blob:https://example.com/1",
                "chrome://crash",
                "something",
                "",
            )) {
            assertEquals(link, LinkTarget.Nowhere, target(link))
        }
    }

    @Test
    fun `a link without encryption leads to the same page with it`() {
        assertEquals(
            LinkTarget.Page("https://example.com/a?b=c"),
            target("http://example.com/a?b=c"),
        )
        assertEquals(LinkTarget.Page("https://example.com/"), target("HTTP://example.com"))
    }

    @Test
    fun `what belongs to other apps is left to them`() {
        for (link in listOf("mailto:a@example.com", "market://details?id=a", "instagram://user")) {
            assertEquals(LinkTarget.OtherApp(link), target(link))
        }
    }

    // Whoever signs in inside of the app of the website has no cookies in Selkie.
    @Test
    fun `the website is better than its app`() {
        val link = "intent://login#Intent;scheme=instagram;end"

        assertEquals(LinkTarget.OtherApp(link), target(link))
        assertEquals(LinkTarget.Page(login), target(link, fallback = login))
        assertEquals(LinkTarget.OtherApp(link), target(link, fallback = "file:///secret"))
    }
}
