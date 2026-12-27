package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Test

class SettingsScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings =
        fakeSettings().apply {
            this[Appearance.Theme] = if (look.isDark) ThemeMode.Dark else ThemeMode.Light
            // There is no wallpaper here.
            this[Appearance.DynamicColor] = false
        }

    @Test
    fun appearance() {
        show {
            SelkieTheme(settings) {
                AppearanceScreen(settings = settings, onBack = {}, onLanguage = {})
            }
        }
        photograph("settings/appearance")
    }
}
