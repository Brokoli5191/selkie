package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Before
import org.junit.Test

class FormatSettingsScreenshots(look: Look) : ScreenshotTest(look) {
    private val settings = fakeSettings()

    @Before
    fun showPage() = show {
        SelkieTheme(selkieColors(look.isDark)) {
            FormatSettingsScreen(
                settings = settings,
                startText = { DownloadPreferences().sortingToStartFrom(decodesAv1 = true) },
                onOpenPage = {},
                onBack = {},
            )
        }
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    private fun writeOwnSorting() {
        settings[Formats.HasOwnSorting] = true
        settings[Formats.Sorting] = "res:1080,vcodec:av01,+hasaud,lang"
        settings[Subtitles.IsOn] = true
        settings[Subtitles.Embed] = true
        settings[Extras.Metadata] = false
        settings[Extras.Thumbnail] = true
        settings[Formats.Start] = StartType.Audio
        compose.waitForIdle()
    }

    @Test
    fun `as it comes`() {
        photograph("settings/format")
        scrollTo("Your own sorting")
        photograph("settings/format_end")
    }

    @Test
    fun `with an own sorting`() {
        writeOwnSorting()
        photograph("settings/format_own_sorting")
        scrollTo("Order")
        photograph("settings/format_own_sorting_end")
    }

    @Test
    fun `asking for an audio format`() {
        settings[Formats.Audio] = AudioChoice.ToMp3
        compose.waitForIdle()
        scrollTo("Convert to MP3")
        compose.onNodeWithText("Convert to MP3").clickForPicture()
        photograph("settings/format_audio_dialog")
    }

    @Test
    fun `asking for an own sorting`() {
        scrollTo("Your own sorting")
        compose.onNodeWithText("Your own sorting").clickForPicture()
        photograph("settings/format_sorting_dialog")
    }
}
