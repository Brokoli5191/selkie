package app.brokoli5191.selkie.ui.settings

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.brokoli5191.selkie.download.SubtitleConversion
import app.brokoli5191.selkie.settings.Extras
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
@Config(qualifiers = "+h1600dp")
@RunWith(RobolectricTestRunner::class)
class SubtitleSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private val openedPages = mutableListOf<String>()

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(settings) {
                SubtitleSettingsScreen(
                    settings = settings,
                    onOpenPage = { openedPages += it },
                    onBack = {},
                )
            }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun turnOn() {
        settings[Subtitles.IsOn] = true
        compose.waitForIdle()
    }

    @Test
    fun `nothing else can be changed while subtitles are off`() {
        val before = settings.subtitlePlace
        val rows =
            listOf(
                "Languages",
                "Automatic subtitles",
                "Translated subtitles",
                "Subtitle format",
                "Pattern for languages",
            )

        for (row in rows) compose.onNodeWithText(row).assertIsNotEnabled().performClick()
        tap("Both")

        compose.onNodeWithText("Cancel").assertDoesNotExist()
        assertFalse(settings[Subtitles.Automatic])
        assertEquals(before, settings.subtitlePlace)

        tap("Download subtitles").assertIsOn()
        assertTrue(settings[Subtitles.IsOn])
        tap("Automatic subtitles").assertIsOn()
        assertTrue(settings[Subtitles.Automatic])
    }

    @Test
    fun `ticked languages become a pattern and other patterns stay`() {
        settings[Subtitles.Languages] = "en.*,-live_chat"
        turnOn()
        compose.onNodeWithText("English, -live_chat").assertIsDisplayed()

        tap("Languages")
        compose.onNodeWithText("German").performScrollTo().performClick()
        tap("Save")

        assertEquals("en.*,-live_chat,de.*", settings[Subtitles.Languages])
        compose.onNodeWithText("English, -live_chat, German").assertIsDisplayed()
    }

    @Test
    fun `subtitles go next to the video, into it or both`() {
        turnOn()

        tap("In video")
        assertTrue(settings[Subtitles.Embed])
        assertFalse(settings[Subtitles.KeepFiles])

        tap("Both")
        assertTrue(settings[Subtitles.Embed])
        assertTrue(settings[Subtitles.KeepFiles])

        tap("As files")
        assertFalse(settings[Subtitles.Embed])
    }

    @Test
    fun `subtitles can be converted`() {
        turnOn()
        tap("Subtitle format")
        tap("SRT")

        assertEquals(SubtitleConversion.Srt, settings[Subtitles.Conversion])
    }

    @Test
    fun `translated ones need automatic ones and a second thought`() {
        turnOn()
        compose.onNodeWithText("Translated subtitles").assertIsNotEnabled()
        tap("Automatic subtitles")

        tap("Translated subtitles")
        tap("Cancel")
        assertFalse(settings[Subtitles.Translated])

        tap("Translated subtitles")
        tap("Turn on")
        assertTrue(settings[Subtitles.Translated])

        tap("Translated subtitles")
        assertFalse(settings[Subtitles.Translated])
    }

    @Test
    fun `SponsorBlock moves subtitles, so the page says it`() {
        val warning = hasText("With SponsorBlock on", substring = true)
        settings[Extras.SponsorBlock] = true
        compose.waitForIdle()
        compose.onNode(warning).assertDoesNotExist()

        turnOn()
        compose.onNode(warning).assertIsDisplayed()

        settings[Extras.SponsorBlock] = false
        compose.waitForIdle()
        compose.onNode(warning).assertDoesNotExist()
    }

    // For experts

    @Test
    fun `everything below makes room bit by bit for what it says`() {
        settings[Extras.SponsorBlock] = true
        compose.waitForIdle()
        val rows = listOf("Languages", "Save subtitles", "For experts")
        fun places() = rows.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top.value }
        val before = places()

        compose.mainClock.autoAdvance = false
        settings[Subtitles.IsOn] = true
        repeat(3) {
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeByFrame()
        }
        places().zip(before).forEach { (now, then) -> assertEquals(then, now, 8f) }

        compose.mainClock.autoAdvance = true
        places().zip(before).forEach { (now, then) -> assertTrue(now > then + 40) }
    }

    @Test
    fun `a pattern is saved as it is written`() {
        turnOn()
        tap("Pattern for languages")
        val field = compose.onNode(hasSetTextAction())

        field.performTextReplacement("en-(GB|US")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("yt-dlp does not understand “en-(GB|US”").assertIsDisplayed()

        field.performTextReplacement("en-(GB|US), -live_chat,")
        tap("Save")
        assertEquals("en-(GB|US),-live_chat", settings[Subtitles.Languages])
    }

    @Test
    fun `the documentation is one tap away`() {
        turnOn()
        tap("Pattern for languages")
        tap("Documentation of yt-dlp")

        assertEquals(listOf("https://github.com/yt-dlp/yt-dlp#subtitle-options"), openedPages)
    }
}
