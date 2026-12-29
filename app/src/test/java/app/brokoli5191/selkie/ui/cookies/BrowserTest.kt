package app.brokoli5191.selkie.ui.cookies

import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.net.Uri
import android.net.http.SslCertificate
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.FakeWebError
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebView.WebViewTransport
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.core.content.withStyledAttributes
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.FakeBrowser
import app.brokoli5191.selkie.cookies.NoBrowser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

/** The WebView of Robolectric does nothing by itself, so the tests report what a real one would. */
@RunWith(RobolectricTestRunner::class)
class BrowserTest {
    private val cookies = FakeBrowser(ApplicationProvider.getApplicationContext())
    private val activity = createActivity()
    private val browser = Browser(HOME)

    private val view: WebView
        get() = browser.window!!.view

    private fun createActivity(): Context =
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    private fun start() = browser.start(activity)

    /** @return whether the browser leaves this link to Selkie */
    private fun WebView.follow(link: String, isTap: Boolean = true, isEmbedded: Boolean = false) =
        webViewClient.shouldOverrideUrlLoading(this, Request(link, isTap, isEmbedded))

    /** A website opens another window. */
    private fun WebView.openWindow(isTap: Boolean = true): WebView? {
        val answer = Message.obtain(Handler(Looper.getMainLooper()))
        answer.obj = WebViewTransport()
        val isOpen = webChromeClient!!.onCreateWindow(this, false, isTap, answer)
        val window = (answer.obj as WebViewTransport).webView
        assertEquals(isOpen, window != null)
        return window
    }

    @Test
    fun `opens the page in a view of its own`() {
        start()
        assertEquals(HOME, shadowOf(view).lastLoadedUrl)
        assertFalse(browser.page.isVisible)
        val first = view

        view.show(HOME)
        start()

        assertSame("nothing may be opened twice", first, view)
        assertTrue(browser.page.isVisible)
        assertEquals("www.instagram.com", browser.page.host)
        assertNull(browser.page.problem)
    }

    @Test
    fun `logins have what they need and websites get nothing else`() {
        start()

        assertTrue(view.settings.javaScriptEnabled)
        assertTrue(view.settings.domStorageEnabled)
        assertTrue(cookies.acceptsThirdParties)
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_YES, view.importantForAutofill)
        assertFalse(view.settings.allowFileAccess)
        assertFalse(view.settings.allowContentAccess)
    }

    @Test
    fun `follows links to other pages`() {
        start()

        assertFalse(view.follow("https://www.instagram.com/accounts/login"))
        assertFalse(view.follow("https://example.com/", isTap = false))
        assertFalse(view.follow("https://example.com/", isEmbedded = true))
    }

    @Test
    fun `opens a link without encryption with it`() {
        start()

        assertTrue(view.follow("http://example.com/login"))
        assertEquals("https://example.com/login", shadowOf(view).lastLoadedUrl)

        // What is embedded in a page does not take the place of it.
        assertTrue(view.follow("http://advertising.com/", isEmbedded = true))
        assertEquals("https://example.com/login", shadowOf(view).lastLoadedUrl)
    }

    // A script or a refresh on the page would otherwise load it for ever.
    @Test
    fun `a page that leads to itself without encryption is loaded only once`() {
        start()
        view.follow("http://example.com/", isTap = false)
        view.show("https://example.com/")

        view.follow("http://example.com/", isTap = false)

        assertEquals(PageProblem.NotSecure, browser.page.problem)
    }

    // Many websites say that somebody is signed in now, and lead back to their first page.
    @Test
    fun `another page can lead back to one without encryption`() {
        start()
        view.follow("http://example.com/")
        view.show("https://example.com/")
        view.follow("https://example.com/login")
        view.show("https://example.com/login")

        view.follow("http://example.com/", isTap = false)

        assertNull(browser.page.problem)
        assertEquals("https://example.com/", shadowOf(view).lastLoadedUrl)
    }

    @Test
    fun `a tapped link without encryption opens its page again`() {
        start()
        view.follow("http://example.com/")
        view.show("https://example.com/")

        view.follow("http://example.com/")

        assertNull(browser.page.problem)
        assertEquals("https://example.com/", shadowOf(view).lastLoadedUrl)
    }

    @Test
    fun `only a tap leads to another app`() {
        start()
        val link = "intent://user#Intent;scheme=instagram;end"

        assertTrue(view.follow(link, isTap = false))
        assertNull(browser.linkToOtherApp)

        assertTrue(view.follow(link))
        assertEquals(link, browser.linkToOtherApp)
        assertEquals(HOME, shadowOf(view).lastLoadedUrl)
    }

    @Test
    fun `opens the website instead of its app if the link names one`() {
        start()
        val page = "https%3A%2F%2Fexample.com%2Flogin"

        view.follow("intent://a#Intent;scheme=a;S.browser_fallback_url=$page;end")

        assertNull(browser.linkToOtherApp)
        assertEquals("https://example.com/login", shadowOf(view).lastLoadedUrl)
    }

    @Test
    fun `remembers the websites but not the rest of the address`() {
        start()
        view.show("https://www.instagram.com/login?token=secret")
        view.show("https://www.instagram.com/")
        view.show("https://accounts.example.com/")

        assertEquals(setOf(HOME, "https://accounts.example.com/"), browser.visited)
    }

    @Test
    fun `goes back page by page`() {
        start()
        view.show(HOME)
        assertFalse(browser.canGoBack)

        view.show("https://www.instagram.com/accounts/login")
        assertTrue(browser.canGoBack)
        browser.goBack()

        assertEquals(1, shadowOf(view).goBackInvocations)
    }

    // This is how "Sign in with Google" works.
    @Test
    fun `a new window lies on top of the first one until it is closed`() {
        start()
        view.show(HOME)
        val first = view

        val second = first.openWindow()!!
        assertSame(second, view)
        assertFalse("there is nothing to look at yet", browser.page.isVisible)
        second.show("https://accounts.example.com/")
        assertEquals("accounts.example.com", browser.page.host)

        second.webChromeClient!!.onCloseWindow(second)

        assertSame(first, view)
        assertEquals("www.instagram.com", browser.page.host)
        assertTrue(shadowOf(second).wasDestroyCalled())
        assertFalse(shadowOf(first).wasDestroyCalled())
    }

    @Test
    fun `going back closes the second window but never the first one`() {
        start()
        view.show(HOME)
        val first = view
        first.openWindow()

        assertTrue(browser.canGoBack)
        browser.goBack()
        assertSame(first, view)

        first.webChromeClient!!.onCloseWindow(first)
        assertSame(first, view)
        assertFalse(shadowOf(first).wasDestroyCalled())
    }

    @Test
    fun `a website cannot open a window without a tap`() {
        start()

        assertNull(view.openWindow(isTap = false))
        assertFalse(browser.canGoBack)
    }

    @Suppress("DEPRECATION") // There is no other way without a real certificate.
    private fun WebView.reportCertificateOf(address: String): SslErrorHandler {
        val handler = Shadow.newInstanceOf(SslErrorHandler::class.java)
        val error = SslError(SslError.SSL_UNTRUSTED, SslCertificate("", "", "", ""), address)
        webViewClient.onReceivedSslError(this, handler, error)
        return handler
    }

    @Test
    fun `a broken certificate is never accepted`() {
        start()
        view.show(HOME)

        val handler = view.reportCertificateOf("https://example.com/")
        view.webViewClient.onPageFinished(view, "https://example.com/")

        assertTrue(shadowOf(handler).wasCancelCalled())
        assertFalse(shadowOf(handler).wasProceedCalled())
        assertEquals(PageProblem.NotSecure, browser.page.problem)
        assertEquals("example.com", browser.page.host)

        browser.goBack()

        assertNull(browser.page.problem)
        assertEquals("www.instagram.com", browser.page.host)
        assertEquals("the page is still there", 0, shadowOf(view).goBackInvocations)
    }

    @Test
    fun `a picture with a broken certificate does not hide the page`() {
        start()

        val handler = view.reportCertificateOf("https://pictures.example.com/1.jpg")
        view.show(HOME)

        assertTrue(shadowOf(handler).wasCancelCalled())
        assertNull(browser.page.problem)
        assertTrue(browser.page.isVisible)
    }

    private val offline =
        FakeWebError(WebViewClient.ERROR_UNKNOWN, "net::ERR_INTERNET_DISCONNECTED")

    @Test
    fun `a page that cannot be loaded can be tried again`() {
        start()

        view.webViewClient.run {
            onPageStarted(view, HOME, null)
            onReceivedError(view, Request(HOME), offline)
            // The error message of the browser arrives like any other page.
            doUpdateVisitedHistory(view, HOME, false)
            onPageCommitVisible(view, HOME)
            onPageFinished(view, HOME)
        }

        assertEquals(PageProblem.Offline, browser.page.problem)
        assertFalse(browser.page.isVisible)
        assertEquals("nobody was on this website", emptySet<String>(), browser.visited)

        browser.tryAgain(activity)
        view.show(HOME)

        assertNull(browser.page.problem)
        assertTrue(browser.page.isVisible)
    }

    @Test
    fun `a page without some of its pictures is still a page`() {
        start()

        view.webViewClient.onReceivedError(
            view,
            Request("https://pictures.example.com/1.jpg", isEmbedded = true),
            offline,
        )

        assertNull(browser.page.problem)
    }

    // Without an answer, Android would close Selkie together with all downloads.
    @Test
    fun `goes on after Android has closed the browser`() {
        start()
        view.show("https://www.instagram.com/accounts/login")
        val closed = view
        closed.openWindow()

        assertTrue(closed.webViewClient.onRenderProcessGone(closed, Gone(hasCrashed = false)))

        assertNull(browser.window)
        assertEquals(PageProblem.Stopped, browser.page.problem)
        assertTrue(shadowOf(closed).wasDestroyCalled())
        assertEquals(setOf(HOME), browser.visited)

        browser.tryAgain(activity)

        assertNotSame(closed, view)
        assertNull(browser.page.problem)
        assertEquals("https://www.instagram.com/accounts/login", shadowOf(view).lastLoadedUrl)
    }

    @Test
    fun `does not blame the memory if the browser has crashed`() {
        start()

        assertTrue(view.webViewClient.onRenderProcessGone(view, Gone(hasCrashed = true)))

        assertEquals(PageProblem.Crashed, browser.page.problem)
    }

    @Test
    fun `websites see the theme of Selkie and not the one of Android`() {
        for (isDark in listOf(true, false)) {
            val themed = activity.inTheme(isDark)

            themed.withStyledAttributes(attrs = intArrayOf(android.R.attr.isLightTheme)) {
                assertEquals(!isDark, getBoolean(0, isDark))
            }
        }
    }

    @Test
    @Config(shadows = [NoBrowser::class])
    fun `says so if there is no WebView`() {
        start()

        assertNull(browser.window)
        assertEquals(PageProblem.NoBrowser, browser.page.problem)
        assertEquals("www.instagram.com", browser.page.host)

        browser.tryAgain(activity)
        browser.goBack()
        browser.reload()
        browser.pause()
        browser.close()
    }

    @Test
    fun `there is nothing to open without an address`() {
        val browser = Browser("")
        browser.start(activity)

        assertNull(browser.window)
        assertEquals(PageProblem.NotFound, browser.page.problem)
    }

    @Test
    fun `turning the phone keeps the page and lets go of the old activity`() {
        start()
        view.show(HOME)
        val window = browser.window!!
        val before = window.attach(activity)
        val turned = createActivity()

        val after = window.attach(turned)
        window.detach(activity)

        assertSame(before, after)
        assertSame(turned, (view.context as MutableContextWrapper).baseContext)
        assertEquals("the page is not loaded again", HOME, view.url)

        window.detach(turned)
        assertSame(
            turned.applicationContext,
            (view.context as MutableContextWrapper).baseContext,
        )
    }

    @Test
    fun `no window goes on in the background`() {
        start()
        val first = view
        val second = first.openWindow()!!

        browser.pause()
        assertTrue(shadowOf(first).wasOnPauseCalled())
        assertTrue(shadowOf(second).wasOnPauseCalled())

        browser.resume()
        assertTrue(shadowOf(first).wasOnResumeCalled())
        assertTrue(shadowOf(second).wasOnResumeCalled())
    }

    @Test
    fun `nothing but the login stays when the browser is closed`() {
        start()
        val first = view
        val second = first.openWindow()!!

        browser.close()

        assertTrue(shadowOf(second).didClearCacheIncludeDiskFiles())
        assertTrue(shadowOf(first).wasDestroyCalled())
        assertTrue(shadowOf(second).wasDestroyCalled())
        assertNull(browser.window)
    }

    @Test
    fun `another app gets no more than the link`() {
        val link =
            "intent://user#Intent;scheme=instagram;package=com.instagram.android;" +
                "component=com.instagram.android/.Hidden;launchFlags=0x3;S.extra=1;end"

        val intent = intentFor(link)!!

        assertEquals("instagram://user", intent.dataString)
        assertEquals("com.instagram.android", intent.`package`)
        assertNull(intent.component)
        assertNull(intent.selector)
        assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE))
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intent.flags)
    }

    // Android ends an app that hands over the address of a file.
    @Test
    fun `what is only for browsers is not handed to other apps`() {
        for (link in
            listOf(
                "intent:///sdcard/a.html#Intent;scheme=file;end",
                "intent://a#Intent;scheme=FILE;end",
                "intent://com.android.contacts/1#Intent;scheme=content;end",
                "intent:alert(1)#Intent;scheme=javascript;end",
            )) {
            assertNull(link, intentFor(link))
        }

        // It names an app and has no address at all.
        assertEquals("com.example", intentFor("intent:#Intent;package=com.example;end")?.`package`)
    }

    // Everything on a website can be a trap.
    @Test
    fun `a link that makes no sense does nothing`() {
        start()

        for (link in listOf("launchFlags=what", "c.letter=", "S.a", "i.number=x")) {
            assertNull(link, intentFor("intent://user#Intent;$link;end"))
            assertTrue(link, view.follow("intent://user#Intent;$link;end"))
        }
    }

    @Suppress("DEPRECATION") // Only Android creates one.
    private class Gone(private val hasCrashed: Boolean) : RenderProcessGoneDetail() {
        override fun didCrash() = hasCrashed

        override fun rendererPriorityAtExit() = WebView.RENDERER_PRIORITY_IMPORTANT
    }

    private class Request(
        private val link: String,
        private val isTap: Boolean = false,
        private val isEmbedded: Boolean = false,
    ) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(link)

        override fun isForMainFrame() = !isEmbedded

        override fun isRedirect() = false

        override fun hasGesture() = isTap

        override fun getMethod() = "GET"

        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    private companion object {
        const val HOME = "https://www.instagram.com/"
    }
}

/** Reports what WebView reports while it opens a page. */
fun WebView.show(address: String) {
    shadowOf(this).pushEntryToHistory(address)
    webChromeClient!!.onProgressChanged(this, 10)
    webViewClient.onPageStarted(this, address, null)
    webViewClient.doUpdateVisitedHistory(this, address, false)
    webViewClient.onPageCommitVisible(this, address)
    webChromeClient!!.onProgressChanged(this, 100)
    webViewClient.onPageFinished(this, address)
}
