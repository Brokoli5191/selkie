package app.brokoli5191.selkie.ui.cookies

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.cookies.FakeBrowser
import app.brokoli5191.selkie.cookies.add
import app.brokoli5191.selkie.database.FakeCookieProfileDao
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.fakeSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SignInViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val cookies = FakeBrowser(context)
    private val store = CookieStore(context)
    private val settings = fakeSettings()
    private val profiles = FakeCookieProfileDao()
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    private fun CoroutineScope.signInTo(address: String) =
        SignInViewModel(address, this, settings, store, profiles).apply {
            browser.start(activity)
        }

    @Test
    fun `a login is in use as soon as somebody is done`() = runTest {
        cookies.createDatabase { add(".instagram.com", "session", "abc") }
        val viewModel = signInTo("https://www.instagram.com/accounts/login")
        val view = viewModel.browser.window!!.view
        view.show("https://www.instagram.com/accounts/login")

        assertEquals(SignInResult.CookiesTurnedOn, viewModel.finish())

        assertTrue(settings[Connection.Cookies])
        assertEquals(listOf("https://www.instagram.com/"), profiles.urls)
        assertEquals(view.settings.userAgentString, settings[Connection.UserAgent])
        assertFalse("only if somebody wants it", settings[Connection.SendUserAgent])
        assertTrue("\tabc\n" in store.lend { it.readText() })

        // Nobody has to read again that cookies are on.
        assertEquals(SignInResult.Saved, viewModel.finish())
    }

    @Test
    fun `without a cookie nothing changes`() = runTest {
        val viewModel = signInTo("https://example.com/")
        viewModel.browser.window!!.view.show("https://example.com/")

        assertEquals(SignInResult.NoCookies, viewModel.finish())

        assertFalse(settings[Connection.Cookies])
        assertEquals("", settings[Connection.UserAgent])
        assertEquals(emptyList<String>(), profiles.urls)
    }

    // The cookies are in the browser then, and nobody would ever find them.
    @Test
    fun `whoever leaves in the middle finds the website on the list`() = runTest {
        cookies.createDatabase { add(".instagram.com", "session", "abc") }
        val viewModel = signInTo("https://www.instagram.com/")
        val view = viewModel.browser.window!!.view
        view.show("https://www.instagram.com/")

        viewModel.onHidden()
        coroutineContext.job.children.forEach { it.join() }

        assertTrue(shadowOf(view).wasOnPauseCalled())
        assertEquals(listOf("https://www.instagram.com/"), profiles.urls)
        assertFalse("nobody has said that the login is done", settings[Connection.Cookies])
    }

    @Test
    fun `the browser is gone when nobody needs it any more`() = runTest {
        val viewModel = signInTo("https://www.instagram.com/")
        val view = viewModel.browser.window!!.view

        ViewModelStore().apply { put("sign in", viewModel) }.clear()

        assertTrue(shadowOf(view).wasDestroyCalled())
    }

    @Test
    fun `opens the address with encryption`() = runTest {
        val view = signInTo("http://www.instagram.com/").browser.window!!.view

        assertEquals("https://www.instagram.com/", shadowOf(view).lastLoadedUrl)
        assertEquals(PageProblem.NotFound, signInTo("file:///secret").browser.page.problem)
    }
}
