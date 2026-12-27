package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.nobody
import org.junit.Test

class SettingsMenuScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()

    private fun photograph(name: String, place: String) =
        photograph("settings/$name") {
            SettingsScreen(settings, place, version = "1.0.0", navigator = nobody<Navigator>())
        }

    @Test
    fun `as it comes`() {
        photograph("menu", place = "Download/Selkie")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("About"))
        photograph("settings/menu_end")
    }

    @Test
    fun `much is changed`() {
        settings[Formats.MaxResolution] = Resolution.P1080
        settings[Subtitles.IsOn] = true
        settings[Subtitles.Languages] = "de.*,en.*,fr.*,hr.*,.*-orig"
        settings[Behavior.AskFirst] = false
        settings[Behavior.Commands] = true
        settings[Connection.MobileData] = true
        settings[Connection.Cookies] = true
        settings[Appearance.Theme] = ThemeMode.Dark
        settings[Updates.App] = false
        photograph("menu_changed", place = "SD card/Selkie")
    }
}
