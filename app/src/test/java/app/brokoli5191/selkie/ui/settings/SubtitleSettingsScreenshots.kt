package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Before
import org.junit.Test

class SubtitleSettingsScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()

    @Before
    fun showPage() = show {
        SelkieTheme(selkieColors(look.isDark)) {
            SubtitleSettingsScreen(settings, onOpenPage = {}, onBack = {})
        }
    }

    private fun open(row: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(row))
        compose.onNodeWithText(row).clickForPicture()
    }

    private fun turnOn() {
        settings[Subtitles.IsOn] = true
        compose.waitForIdle()
    }

    @Test fun `turned off`() = photograph("settings/subtitles_off")

    @Test
    fun `turned on`() {
        settings[Subtitles.Languages] = "en.*,de.*,.*-orig,pt-BR,-live_chat"
        settings[Subtitles.Automatic] = true
        settings[Subtitles.Embed] = true
        settings[Extras.SponsorBlock] = true
        turnOn()
        photograph("settings/subtitles_on")
        compose
            .onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText("Pattern for languages"))
        photograph("settings/subtitles_on_end")
    }

    @Test
    fun `asking for languages`() {
        settings[Subtitles.Languages] = "de.*,.*-orig,-live_chat"
        turnOn()
        open("Languages")
        photograph("settings/subtitles_languages_dialog")
    }

    @Test
    fun `asking for a pattern`() {
        settings[Subtitles.Languages] = "de.*,en-(GB|US"
        turnOn()
        open("Pattern for languages")
        photograph("settings/subtitles_pattern_dialog")
    }

    @Test
    fun `warning before translated ones`() {
        settings[Subtitles.Automatic] = true
        turnOn()
        open("Translated subtitles")
        photograph("settings/subtitles_translated_dialog")
    }
}
