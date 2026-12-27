package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Before
import org.junit.Test

class NetworkSettingsScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()

    @Before
    fun showPage() = show {
        SelkieTheme(selkieColors(look.isDark)) {
            NetworkSettingsScreen(settings, onBack = {}, onCookies = {}, onProxyChosen = {})
        }
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    private fun open(row: String) {
        scrollTo(row)
        compose.onNodeWithText(row).press()
        compose.waitForIdle()
    }

    private fun write(text: String) =
        compose.onNode(hasSetTextAction()).performTextReplacement(text)

    @Test
    fun `as it comes`() {
        photograph("settings/network")
        scrollTo("Cookies")
        photograph("settings/network_end")
    }

    @Test
    fun `much is changed`() {
        settings[Connection.MobileData] = true
        settings[Connection.LimitRate] = true
        settings[Connection.MaxRate] = 2_500
        settings[Connection.Aria2c] = true
        settings[Connection.UseProxy] = true
        settings[Connection.Proxy] = "socks5://marta:secret@192.168.1.5:1080"
        photograph("settings/network_changed")
        scrollTo("Cookies")
        photograph("settings/network_changed_end")
    }

    @Test
    fun `asking for a speed limit`() {
        open("Speed limit")
        write("2.5")
        photograph("settings/network_speed_dialog")
        write("fast")
        photograph("settings/network_speed_problem")
    }

    @Test
    fun `asking for a proxy`() {
        open("Proxy")
        photograph("settings/network_proxy_dialog")
        write("192.168.1.5:1080")
        photograph("settings/network_proxy_problem")
    }
}
