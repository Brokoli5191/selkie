package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.settings.Subtitles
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
import org.robolectric.annotation.Config

/** The window is so high that nothing has to be scrolled. */
@Config(qualifiers = "+h2400dp")
@RunWith(RobolectricTestRunner::class)
class FormatSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private val openedPages = mutableListOf<String>()

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(settings) {
                FormatSettingsScreen(
                    settings = settings,
                    startText = { "res,lang" },
                    onOpenPage = { openedPages += it },
                    onBack = {},
                )
            }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun choose(row: String, option: String) {
        tap(row)
        tap(option)
    }

    private fun useOwnSorting() {
        settings[Formats.Sorting] = "res:480"
        settings[Formats.HasOwnSorting] = true
        compose.waitForIdle()
    }

    @Test
    fun `a tap reaches the setting`() {
        compose.onNode(hasText("Audio") and isToggleable()).performClick()
        assertEquals(StartType.Audio, settings[Formats.Start])

        tap("Plays everywhere")
        assertEquals(VideoFormat.Compatible, settings[Formats.Video])

        tap("Save as MKV")
        assertTrue(settings[Formats.MergeToMkv])

        val hadPicture = settings[Extras.Thumbnail]
        tap("Preview picture in the file")
        assertEquals(!hadPicture, settings[Extras.Thumbnail])

        tap("Prefer original audio")
        assertFalse(settings[Formats.PreferOriginalAudio])

        val hadSquares = settings[Extras.CropArtwork]
        tap("Square covers")
        assertEquals(!hadSquares, settings[Extras.CropArtwork])

        tap("Song details")
        assertFalse(settings[Extras.Metadata])
    }

    @Test
    fun `lists reach the settings`() {
        choose("Maximum resolution", "1080p")
        assertEquals(Resolution.P1080, settings[Formats.MaxResolution])

        choose("As on the website", "Convert to MP3")
        assertEquals(AudioChoice.ToMp3, settings[Formats.Audio])

        choose("Audio quality", "128\u00A0kbps")
        assertEquals(AudioQuality.Kbps128, settings[Formats.Quality])
    }

    @Test
    fun `rows that do not count do nothing`() {
        useOwnSorting()
        settings[Extras.Metadata] = false
        val before = settings[Formats.PreferOriginalAudio] to settings[Extras.CropArtwork]

        tap("Plays everywhere")
        for (row in listOf("Maximum resolution", "Audio quality", "Prefer original audio")) {
            compose.onNodeWithText(row).assertIsNotEnabled().performClick()
        }
        compose.onNodeWithText("Square covers").assertIsNotEnabled().performClick()

        assertEquals(VideoFormat.Quality, settings[Formats.Video])
        assertEquals(before, settings[Formats.PreferOriginalAudio] to settings[Extras.CropArtwork])
        compose.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test
    fun `the quality still counts for what is converted`() {
        useOwnSorting()
        compose.onNodeWithText("Audio quality").assertIsNotEnabled()

        choose("As on the website", "Convert to MP3")

        compose.onNodeWithText("Audio quality").assertIsEnabled()
    }

    // yt-dlp can only put subtitles into MKV files without problems.
    @Test
    fun `subtitles in the video need MKV`() {
        compose.onNodeWithText("Save as MKV").assertIsOff()
        settings[Subtitles.IsOn] = true
        settings[Subtitles.Embed] = true
        compose.waitForIdle()

        compose.onNodeWithText("Save as MKV").assertIsOn().assertIsNotEnabled().performClick()

        assertFalse(settings[Formats.MergeToMkv])
        compose.onNodeWithText("On because subtitles go into the videos").assertIsDisplayed()
    }

    // An own order of formats

    @Test
    fun `an own order begins with the settings and counts once it is saved`() {
        tap("Your own sorting")
        compose.onNodeWithText("res,lang").assertIsDisplayed()
        tap("Cancel")
        assertFalse(settings[Formats.HasOwnSorting])
        assertEquals("", settings[Formats.Sorting])

        tap("Your own sorting")
        tap("Save")
        assertTrue(settings[Formats.HasOwnSorting])
        assertEquals("res,lang", settings[Formats.Sorting])
    }

    @Test
    fun `an own order survives being switched off`() {
        useOwnSorting()

        tap("Your own sorting")
        assertFalse(settings[Formats.HasOwnSorting])
        tap("Your own sorting")

        assertTrue(settings[Formats.HasOwnSorting])
        assertEquals("res:480", settings[Formats.Sorting])
    }

    @Test
    fun `an own order can start again from the settings`() {
        useOwnSorting()
        tap("Order")
        tap("Start from my settings")
        tap("Save")

        assertEquals("res,lang", settings[Formats.Sorting])
    }

    @Test
    fun `mistakes cannot be saved`() {
        useOwnSorting()
        tap("Order")
        val field = compose.onNode(hasSetTextAction())

        field.performTextReplacement("res:480,vcodec av01")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("yt-dlp does not understand “vcodec av01”").assertIsDisplayed()

        field.performTextReplacement(" ")
        compose.onNodeWithText("Save").assertIsNotEnabled()

        field.performTextReplacement("res:480, vcodec:av01,")
        tap("Save")
        assertEquals("res:480,vcodec:av01", settings[Formats.Sorting])
    }

    @Test
    fun `the documentation is one tap away`() {
        tap("Your own sorting")
        tap("Documentation of yt-dlp")

        assertEquals(listOf("https://github.com/yt-dlp/yt-dlp#sorting-formats"), openedPages)
    }
}
