package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NetworkSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private var cookiesOpened = 0
    private var proxiesChosen = 0

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(settings) {
                NetworkSettingsScreen(
                    settings,
                    onBack = {},
                    onCookies = { cookiesOpened++ },
                    onProxyChosen = { proxiesChosen++ },
                )
            }
        }
    }

    private fun row(text: String) =
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text)).let {
            compose.onNodeWithText(text)
        }

    private fun write(text: String) =
        compose.onNode(hasSetTextAction()).performTextReplacement(text)

    private fun tap(button: String) = compose.onNodeWithText(button).performClick()

    @Test
    fun `switches and rows do what they say`() {
        row("Use mobile data").assertIsOff().performClick().assertIsOn()
        assertTrue(settings[Connection.MobileData])
        row("Only IPv4").performClick()
        assertTrue(settings[Connection.ForceIpv4])
        row("Cookies").performClick()
        assertEquals(1, cookiesOpened)
    }

    @Test
    fun `the number of parts can be chosen as long as there is no speed limit`() {
        val slider = compose.onNode(keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        row("Connections per download")
        slider.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(20f)) }
        compose.waitForIdle()
        assertEquals(20, settings[Connection.Fragments])

        row("Download with aria2c").performClick()
        assertTrue(settings[Connection.Aria2c])
        compose.onNodeWithText("aria2c loads the rest", substring = true).assertExists()
        slider.assertIsEnabled()

        settings[Connection.LimitRate] = true
        slider.assertIsNotEnabled()
    }

    @Test
    fun `a speed limit is set in the unit that somebody chooses`() {
        row("Speed limit").performClick()
        write("2.5")
        tap("Save")
        assertTrue(settings[Connection.LimitRate])
        assertEquals(2_500, settings[Connection.MaxRate])

        row("2.5\u00A0MB/s").performClick()
        tap("KB/s")
        write("fast")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        write("300")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
        assertEquals(300, settings[Connection.MaxRate])

        row("300\u00A0KB/s").performClick()
        write("")
        tap("Save")
        assertFalse(settings[Connection.LimitRate])
        assertEquals(300, settings[Connection.MaxRate])
    }

    @Test
    fun `turning the proxy on asks for its address`() {
        row("Proxy").performClick()
        assertFalse(settings[Connection.UseProxy])
        write("localhost:9050")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        write(" socks5h://localhost:9050 ")
        compose.onNodeWithText("Save").assertIsEnabled()
        tap("Save")

        assertTrue(settings[Connection.UseProxy])
        assertEquals("socks5h://localhost:9050", settings[Connection.Proxy])
        assertEquals(1, proxiesChosen)
        row("Download with aria2c").assertIsNotEnabled()

        row("Proxy").performClick()
        assertFalse(settings[Connection.UseProxy])
        assertEquals("socks5h://localhost:9050", settings[Connection.Proxy])
        assertEquals(1, proxiesChosen)
        row("Proxy").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertTrue(settings[Connection.UseProxy])
        assertEquals(2, proxiesChosen)
    }

    @Test
    fun `nobody sees the password of a proxy, and it is not lost`() {
        settings[Connection.Proxy] = "http://marta:secret@10.0.0.1:3128"
        settings[Connection.UseProxy] = true
        compose.waitForIdle()
        compose.onNode(hasText("secret", substring = true)).assertDoesNotExist()

        row("Address of the proxy").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("http://***@10.0.0.1:3128")
        write("http://***@10.0.0.2:3128")
        tap("Save")

        assertEquals("http://marta:secret@10.0.0.2:3128", settings[Connection.Proxy])
    }

    @Test
    fun `an empty address turns the proxy off`() {
        settings[Connection.Proxy] = "http://10.0.0.1"
        settings[Connection.UseProxy] = true

        row("Address of the proxy").performClick()
        write("")
        tap("Save")

        assertFalse(settings[Connection.UseProxy])
        assertEquals("", settings[Connection.Proxy])
    }
}
