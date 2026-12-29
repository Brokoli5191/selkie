package app.brokoli5191.selkie.ui.cookies

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager.LayoutParams
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.getSystemService
import androidx.core.view.children
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.MainActivity
import app.brokoli5191.selkie.QuickDownloadActivity
import app.brokoli5191.selkie.appModule
import app.brokoli5191.selkie.cookies.FakeBrowser
import app.brokoli5191.selkie.cookies.NoBrowser
import app.brokoli5191.selkie.cookies.add
import app.brokoli5191.selkie.cookies.loginPageOf
import app.brokoli5191.selkie.database.CookieProfileDao
import app.brokoli5191.selkie.database.FakeCookieProfileDao
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.download.failure
import app.brokoli5191.selkie.download.task
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.Pages
import app.brokoli5191.selkie.ui.navigation.PagesOnly
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.showKeyboard
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

/** Walks through the pages as somebody would, with everything behind them but the internet. */
@RunWith(RobolectricTestRunner::class)
class CookiePagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val browser = FakeBrowser(context)
    private val settings = fakeSettings()
    private var profiles = FakeCookieProfileDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val queue = TestQueue(TestScope())
    private val koin = koinApplication {
        allowOverride(true)
        modules(
            appModule(context, scope),
            module {
                single<Settings> { settings }
                single<CookieProfileDao> { profiles }
                single<Downloader> { queue.downloader }
            },
        )
    }

    private val instagram = "https://www.instagram.com/"
    private val patreon = "https://www.patreon.com/"
    private val document = Uri.parse("content://documents/cookies.txt")

    @After
    fun tearDown() {
        koin.close()
        scope.cancel()
    }

    private fun show(content: @Composable () -> Unit) {
        compose.activityRule.scenario.onActivity { activity ->
            activity.enableEdgeToEdge()
            activity.setContent {
                KoinIsolatedContext(koin) {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides Files()) {
                        SelkieTheme(content = content)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The page with the websites, from which everything else can be reached. */
    private fun showCookies(vararg websites: String) = showPages(Route.Cookies, *websites)

    private fun showPages(start: Route, vararg websites: String) {
        browser.createDatabase {
            add(".instagram.com", "session", "abc")
            add(".patreon.com", "session", "def")
        }
        profiles = FakeCookieProfileDao(*websites)
        show {
            val controller = rememberNavController()
            Pages(controller, start = start) {
                cookiePages { PagesOnly(controller, it) }
            }
        }
    }

    private fun waitUntil(condition: () -> Boolean) = compose.waitUntil(10_000, condition)

    private fun waitForText(text: String) = waitUntil {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun click(text: String) =
        compose.onNode(hasText(text) and hasClickAction()).performClick()

    private val webView: WebView?
        get() = compose.activity.window.decorView.findWebView()

    private fun View.findWebView(): WebView? =
        this as? WebView
            ?: (this as? ViewGroup)?.children?.firstNotNullOfOrNull { it.findWebView() }

    private fun waitForWebView(): WebView {
        waitUntil { webView != null }
        return webView!!
    }

    private fun WebView.open(address: String) = compose.runOnIdle { show(address) }

    @Test
    fun `somebody signs in to a website and downloads use it`() {
        showCookies()
        waitForText("Not signed in anywhere")

        click("Sign in to a website")
        compose.onNode(hasSetTextAction()).performTextInput("instagram.com")
        click("Open")

        val view = waitForWebView()
        assertEquals("https://instagram.com/", shadowOf(view).lastLoadedUrl)
        compose.onNodeWithText("instagram.com").assertExists()
        compose.onNodeWithText("Done").assertIsNotEnabled()

        view.open(instagram)
        compose.onNodeWithText("www.instagram.com").assertExists()
        click("Done")

        waitForText("1 cookie")
        compose.onNodeWithText("Use your logins").assertIsOn()
        assertEquals(listOf(instagram), profiles.urls)
        assertEquals(
            "Downloads now use your logins",
            ShadowToast.getTextOfLatestToast(),
        )
        assertTrue(shadowOf(view).wasDestroyCalled())
    }

    @Test
    fun `downloads that have failed for want of a login start again with it`() {
        val failed = TaskState.Failed(failure(ErrorCategory.LoginRequired).error)
        val post = task(1, failed).copy(url = "https://www.instagram.com/p/1/")
        val other = task(2, failed).copy(url = "https://www.instagram.com/p/2/")
        queue.downloader.enqueue(post, other)
        showPages(Route.SignIn(loginPageOf(post.pageUrl), taskId = "1"))

        val view = waitForWebView()
        assertEquals(List(2) { failed }, listOf(1, 2).map(queue::stateOf))
        view.open(instagram)
        click("Done")

        waitUntil { queue.stateOf(1) == TaskState.Queued }
        assertEquals(TaskState.Queued, queue.stateOf(2))
        assertTrue(settings[Connection.Cookies])
    }

    @Test
    fun `it does not start again if somebody only closes the browser`() {
        queue.enqueue(1)
        queue.finish(1, failure(ErrorCategory.LoginRequired))
        showPages(Route.SignIn(instagram, taskId = "1"))

        waitForWebView().open(instagram)
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()

        assertTrue(queue.stateOf(1) is TaskState.Failed)
    }

    @Test
    fun `what is not an address is not opened`() {
        showCookies()
        waitForText("Not signed in anywhere")
        click("Sign in to a website")
        compose.onNodeWithText("Open").assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextInput("hello")
        click("Open")
        compose.onNodeWithText("This is not the address of a website").assertExists()

        // Nobody has to read this while the address is being corrected.
        compose.onNode(hasSetTextAction()).performTextInput(".com")
        compose.onNodeWithText("This is not the address of a website").assertDoesNotExist()
        assertNull(webView)
    }

    @Test
    fun `reads the clipboard only after a tap`() {
        context
            .getSystemService<ClipboardManager>()!!
            .setPrimaryClip(ClipData.newPlainText(null, "Look at this: ${instagram}p/abc/"))
        showCookies()
        waitForText("Not signed in anywhere")
        click("Sign in to a website")
        compose.onNodeWithText("${instagram}p/abc/").assertDoesNotExist()

        compose.onNodeWithContentDescription("Paste").performClick()

        compose.onNode(hasSetTextAction()).assertTextContains("${instagram}p/abc/")
    }

    @Test
    fun `a tap on a website opens it again`() {
        showCookies(instagram)
        waitForText("instagram.com")

        click("instagram.com")

        assertEquals(instagram, shadowOf(waitForWebView()).lastLoadedUrl)
    }

    @Test
    fun `asks before a website is removed`() {
        showCookies(instagram, patreon)
        waitForText("instagram.com")

        compose.onNodeWithContentDescription("Remove instagram.com").performClick()
        click("Cancel")
        assertEquals(2, profiles.urls.size)

        compose.onNodeWithContentDescription("Remove instagram.com").performClick()
        click("Remove")

        waitUntil { profiles.urls == listOf(patreon) }
        waitUntil {
            compose.onAllNodesWithText("instagram.com").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("patreon.com").assertExists()
    }

    @Test
    fun `says so if a cookie could not be deleted`() {
        browser.stubborn = setOf("session")
        showCookies(instagram, patreon)
        waitForText("instagram.com")

        compose.onNodeWithContentDescription("Remove instagram.com").performClick()
        click("Remove")

        waitForText("1 cookie could not be deleted. To get rid of it, remove all websites.")
        compose.onNodeWithText("instagram.com").assertExists()
    }

    // It has an effect on every download, so it must not be hidden while it is on.
    @Test
    fun `the switch stays until somebody has turned it off`() {
        settings[Connection.Cookies] = true
        showCookies(instagram)
        waitForText("instagram.com")

        compose.onNodeWithContentDescription("Remove instagram.com").performClick()
        click("Remove")
        waitForText("Not signed in anywhere")

        compose.onNodeWithText("Use your logins").assertIsOn().performClick()
        compose.onNodeWithText("Use your logins").assertDoesNotExist()
        assertFalse(settings[Connection.Cookies])
    }

    @Test
    fun `warns before it saves a file that is as good as a password`() {
        val saved = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(document, saved)
        // Only one website, so that nobody has to scroll.
        showCookies(instagram)
        waitForText("instagram.com")

        click("Save as a file")
        compose.onNodeWithText("Save your logins as a file?").assertExists()
        assertEquals(0, saved.size())
        click("Save")

        waitForText("File saved")
        assertTrue("\tsession\tabc\n" in saved.toString("UTF-8"))
    }

    @Test
    fun `takes over the logins from the file of another browser`() {
        val file = "# Netscape HTTP Cookie File\n.example.com\tTRUE\t/\tTRUE\t0\tid\tabc\n"
        shadowOf(context.contentResolver).registerInputStream(document, file.byteInputStream())
        showCookies()
        waitForText("Not signed in anywhere")

        click("Load from a file")

        waitForText("Login for 1 website loaded")
        waitForText("example.com")
    }

    @Test
    fun `says so if there is no login in a file`() {
        shadowOf(context.contentResolver).registerInputStream(document, "a".byteInputStream())
        showCookies()
        waitForText("Not signed in anywhere")

        click("Load from a file")

        waitForText("No login found")
        compose.onNodeWithText("Not signed in anywhere").assertExists()
    }

    @Test
    @Config(shadows = [NoBrowser::class])
    fun `says so if there is no WebView`() {
        showCookies()

        waitForText("Not signed in anywhere")
        compose.onNodeWithText("Android System WebView", substring = true).assertExists()
        compose.onNodeWithText("Sign in to a website").assertDoesNotExist()
        compose.onNodeWithText("Load from a file").assertDoesNotExist()

        show { SignInPage(instagram, onDone = {}, onBack = {}) }
        compose.onNodeWithText("Android System WebView", substring = true).assertExists()
        compose.onNodeWithText("Retry").assertExists()
    }

    @Test
    fun `turning the phone does not interrupt a login`() {
        var isOpen by mutableStateOf(true)
        val content = @Composable { if (isOpen) SignInPage(instagram, onDone = {}, onBack = {}) }
        show(content)
        val view = waitForWebView()
        view.open("${instagram}accounts/login")
        val before = compose.activity

        compose.activityRule.scenario.recreate()
        show(content)

        assertNotEquals(before, compose.activity)
        assertSame(view, waitForWebView())
        assertFalse(shadowOf(view).wasDestroyCalled())
        assertEquals("${instagram}accounts/login", view.url)
        compose.onNodeWithText("www.instagram.com").assertExists()

        isOpen = false
        compose.waitForIdle()
        assertTrue(shadowOf(view).wasDestroyCalled())
    }

    @Test
    fun `goes back in the browser first and then leaves`() {
        var hasLeft = false
        show {
            // Whoever shows the page, for example the pages of the app or the sheet
            BackHandler { hasLeft = true }
            SignInPage(instagram, onDone = {}, onBack = {})
        }
        val view = waitForWebView()
        view.open(instagram)
        view.open("${instagram}accounts/login")
        fun goBack() = compose.runOnIdle {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }

        goBack()
        assertEquals(1, shadowOf(view).goBackInvocations)
        assertFalse(hasLeft)

        // This is what the WebView reports afterwards.
        compose.runOnIdle { view.webViewClient.doUpdateVisitedHistory(view, instagram, false) }
        goBack()
        assertTrue(hasLeft)
    }

    @Test
    fun `closes without a word about a login`() {
        var hasLeft = false
        show { SignInPage(instagram, onDone = {}, onBack = { hasLeft = true }) }
        waitForWebView().open(instagram)

        compose.onNodeWithContentDescription("Close").performClick()

        assertTrue(hasLeft)
        assertNull(ShadowToast.getLatestToast())
        assertFalse(settings[Connection.Cookies])
    }

    @Test
    fun `asks before another app is opened`() {
        show { SignInPage(instagram, onDone = {}, onBack = {}) }
        val view = waitForWebView()
        view.open(instagram)

        compose.runOnIdle { view.webViewClient.shouldOverrideUrlLoading(view, Tap) }
        compose
            .onNodeWithText("If you sign in there, Selkie does not get the login.")
            .assertExists()
        assertNull(shadowOf(compose.activity).nextStartedActivity)

        click("Open")

        val intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Tap.url, intent.data)
        compose.onNodeWithText("Open in another app?").assertDoesNotExist()
    }

    @Test
    fun `the page makes room for the keyboard`() {
        show {
            SignInScreen(PageState(instagram, isVisible = true), false, nobody()) {
                Box(Modifier.fillMaxSize().testTag("page"))
            }
        }
        fun height() = compose.onNodeWithTag("page").fetchSemanticsNode().size.height
        val before = height()

        compose.runOnIdle { compose.activity.showKeyboard(height = 900) }

        assertEquals(before - 900, height())
    }

    @Test
    @Suppress("DEPRECATION") // Older versions of Android have nothing else.
    fun `Android does not move the windows for the keyboard`() {
        for (activity in listOf(MainActivity::class, QuickDownloadActivity::class)) {
            val name = ComponentName(compose.activity, activity.java)
            val info = compose.activity.packageManager.getActivityInfo(name, 0)

            assertEquals("$activity", LayoutParams.SOFT_INPUT_ADJUST_RESIZE, info.softInputMode)
        }
    }

    // The sheet with the options of a download has no pages, so a login has to open above it.
    @Test
    @Suppress("DEPRECATION")
    fun `works in a dialog as well`() {
        var isOpen by mutableStateOf(true)
        show {
            if (isOpen) {
                Dialog(onDismissRequest = { isOpen = false }) {
                    SignInPage(instagram, onDone = {}, onBack = { isOpen = false })
                }
            }
        }
        val dialog = ShadowDialog.getLatestDialog()
        val window = dialog.window!!
        waitUntil { window.decorView.findWebView() != null }
        val view = window.decorView.findWebView()!!
        assertEquals(LayoutParams.SOFT_INPUT_ADJUST_RESIZE, window.keyboardMode)
        assertEquals(
            LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED,
            compose.activity.window.keyboardMode,
        )

        view.open(instagram)
        view.open("${instagram}accounts/login")
        compose.runOnIdle { dialog.onBackPressed() }
        assertEquals(1, shadowOf(view).goBackInvocations)
        assertTrue(isOpen)

        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
        assertFalse(isOpen)
        assertTrue(shadowOf(view).wasDestroyCalled())
    }

    private val Window.keyboardMode: Int
        get() = attributes.softInputMode and LayoutParams.SOFT_INPUT_MASK_ADJUST

    /** Somebody has tapped a link to an app. */
    private object Tap : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse("market://details?id=com.instagram.android")

        override fun isForMainFrame() = true

        override fun isRedirect() = false

        override fun hasGesture() = true

        override fun getMethod() = "GET"

        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    /** Chooses a place for a file at once. */
    private inner class Files : ActivityResultRegistryOwner {
        override val activityResultRegistry =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    if (contract is CreateDocument) assertEquals("cookies.txt", input)
                    dispatchResult(
                        requestCode,
                        Activity.RESULT_OK,
                        Intent().setData(document),
                    )
                }
            }
    }
}
