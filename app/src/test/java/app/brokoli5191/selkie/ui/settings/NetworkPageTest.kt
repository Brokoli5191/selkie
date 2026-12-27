package app.brokoli5191.selkie.ui.settings

import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.net.LocalNetwork
import app.brokoli5191.selkie.ui.FakeUser
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.PagesOnly
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner

/** The page as the app connects it, with the question that Android asks about a proxy at home. */
@RunWith(RobolectricTestRunner::class)
class NetworkPageTest {
    @get:Rule val compose = createComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val settings = fakeSettings()
    private val user = FakeUser()
    private val lookedUp = CopyOnWriteArrayList<String>()

    @Before
    fun show() {
        val network =
            LocalNetwork(application, settings) { host ->
                lookedUp += host
                InetAddress.getAllByName(host).asList()
            }
        startKoin { modules(module { single { settings } }, module { single { network } }) }
        compose.setContent {
            val controller = rememberNavController()
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
                SelkieTheme(settings) {
                    NavHost(controller, startDestination = Route.Network) {
                        behaviorPages { PagesOnly(controller, it) }
                    }
                }
            }
        }
    }

    @After fun tearDown() = stopKoin()

    private fun tapProxy() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Proxy"))
        compose.onNodeWithText("Proxy").performClick()
    }

    private fun useProxy(address: String) {
        tapProxy()
        compose.onNode(hasSetTextAction()).performTextReplacement(address)
        compose.onNodeWithText("Save").performClick()
        // That happens on another thread.
        compose.waitUntil(timeoutMillis = 10_000) { lookedUp.isNotEmpty() }
        compose.waitForIdle()
    }

    @Test
    fun `asks for access to the network at home if the proxy is there`() {
        useProxy("http://192.168.1.2:3128")
        compose.waitUntil(timeoutMillis = 10_000) { user.questions.isNotEmpty() }
        assertEquals(listOf(LocalNetwork.PERMISSION), user.questions)

        // Off and on again. Android has the answer already.
        tapProxy()
        tapProxy()
        compose.waitForIdle()
        assertEquals(1, user.questions.size)
    }

    @Test
    fun `asks nothing for a proxy on the phone itself`() {
        useProxy("socks5h://127.0.0.1:9050")

        assertEquals(emptyList<Any?>(), user.questions)
    }
}
