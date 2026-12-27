package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The window is so high that nothing has to be scrolled. */
@Config(qualifiers = "+h1600dp")
@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private val opened = mutableListOf<Route>()
    private val navigator =
        object : Navigator {
            override fun open(route: Route) {
                opened += route
            }

            override fun back() = Unit

            override fun download(links: List<String>) = Unit
        }

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(settings) {
                SettingsScreen(settings, "Download/Selkie", version = "1.0.0", navigator)
            }
        }
    }

    private fun assertRow(title: String, text: String) {
        compose.waitForIdle()
        compose.onNodeWithText(title).assertTextEquals(title, text)
    }

    @Test
    fun `every row leads to its page`() {
        val pages =
            mapOf(
                "Format" to Route.Format,
                "Subtitles" to Route.Subtitles,
                "Folders" to Route.Folders,
                "Downloads" to Route.Downloads,
                "Network" to Route.Network,
                "Cookies" to Route.Cookies,
                "Commands" to Route.Commands,
                "Appearance" to Route.Appearance,
                "Language" to Route.Language,
                "Updates" to Route.Updates,
                "Troubleshooting" to Route.Troubleshooting,
                "About" to Route.About,
            )

        for (title in pages.keys) compose.onNodeWithText(title).performClick()

        assertEquals(pages.values.toList(), opened)
    }

    @Test
    fun `the rows say what is set now`() {
        assertRow("Format", "Best quality")
        assertRow("Subtitles", "Off")
        assertRow("Folders", "Download/Selkie")
        assertRow("Downloads", "Asks first")
        assertRow("Network", "Only over Wi-Fi")
        assertRow("Cookies", "Off")
        assertRow("Language", "English (United States)")
        assertRow("Updates", "For Selkie and yt-dlp")
        assertRow("About", "Version 1.0.0")

        settings[Formats.MaxResolution] = Resolution.P1080
        settings[Subtitles.IsOn] = true
        settings[Subtitles.Languages] = "de.*,en.*"
        settings[Behavior.AskFirst] = false
        settings[Connection.MobileData] = true
        settings[Connection.Cookies] = true
        settings[Updates.App] = false
        assertRow("Format", "Best quality, up to 1080p")
        assertRow("Subtitles", "German, English")
        assertRow("Downloads", "Downloads shared links at once")
        assertRow("Network", "Over Wi-Fi and mobile data")
        assertRow("Cookies", "On")
        assertRow("Updates", "Only for yt-dlp")
    }

    @Test
    fun `the format is the one that new downloads start with`() {
        settings[Formats.Video] = VideoFormat.Compatible
        settings[Formats.MaxResolution] = Resolution.P720
        assertRow("Format", "Up to 720p, plays everywhere")

        settings[Formats.HasOwnSorting] = true
        settings[Formats.Sorting] = "res:480"
        assertRow("Format", "Your own sorting")

        settings[Formats.Start] = StartType.Audio
        settings[Formats.Audio] = AudioChoice.ToMp3
        assertRow("Format", "Audio: MP3")
    }
}
