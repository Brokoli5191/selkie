package app.brokoli5191.selkie.ui.format

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.VideoClip
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.Finger
import app.brokoli5191.selkie.ui.component.DoubleTapsCountOnce
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class FormatScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = fakeSettings()
    private val choices = mutableListOf<FormatChoice>()
    private val restoration by lazy { StateRestorationTester(compose) }

    private fun show(
        info: VideoInfo = FormatSamples.video,
        kind: DownloadKind = DownloadKind.Video,
        shortageOf: (FormatChoice) -> Shortage? = { null },
    ) = restoration.setContent {
        SelkieTheme(settings) {
            DoubleTapsCountOnce {
                FormatScreen(
                    info = info,
                    kind = kind,
                    settings = settings,
                    onDownload = { choices += it },
                    onBack = {},
                    shortageOf = shortageOf,
                )
            }
        }
    }

    /** The main action can lie on top of a row, so this is no tap with a finger. */
    private fun press(what: SemanticsMatcher) {
        compose.onNode(what and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun press(text: String) = press(hasText(text))

    private fun pressRow(key: String, text: String) {
        compose.onNode(hasScrollToKeyAction()).performScrollToKey(key)
        press(text)
    }

    private fun enter(label: String, text: String) =
        compose.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(text)

    private fun download(): FormatChoice {
        press(hasText("Download", substring = true) and hasText("Download only a part").not())
        return choices.last()
    }

    private fun FormatChoice.ids() = formats.map { it.formatId }

    private fun lastSharedText(): String? {
        val chooser =
            shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        @Suppress("DEPRECATION")
        val intent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        return intent?.getStringExtra(Intent.EXTRA_TEXT)
    }

    @Test
    fun `whoever changes nothing gets the suggestion`() {
        show()

        assertEquals(FormatChoice(FormatSamples.video.suggestedFormats), download())
    }

    @Test
    fun `only a format that does not fit says so`() {
        val large = setOf("399", "299")
        show { choice ->
            Shortage(needed = 380_000_000, free = 210_000_000).takeIf {
                choice.formats.any { it.formatId in large }
            }
        }
        val warning = hasText("This needs about 380\u00A0MB", substring = true)
        compose.onNode(isSelected() and warning).assertExists()

        // It is not only the suggestion.
        choose("format 299", "1080p60", "H.264")
        compose.onNode(isSelected() and warning).assertExists()
        // Its sound is chosen as well, but that is not what is so large.
        compose.onAllNodes(warning).assertCountEquals(1)

        choose("format 298", "720p60", "H.264")
        compose.onNode(warning).assertDoesNotExist()
        assertEquals(listOf("298", "140"), download().ids())
    }

    private fun choose(key: String, quality: String, codec: String) {
        compose.onNode(hasScrollToKeyAction()).performScrollToKey(key)
        compose
            .onAllNodesWithText(quality)
            .filterToOne(hasText(codec, substring = true))
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    @Test
    fun `a video can be chosen without its sound getting lost`() {
        show()

        compose.onNode(hasScrollToKeyAction()).performScrollToKey("format 298")
        compose
            .onAllNodesWithText("720p60")
            .filterToOne(hasText("H.264", substring = true))
            .performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf("298", "140"), download().ids())
    }

    @Test
    fun `the way back to the suggestion stays open`() {
        show()
        pressRow("format 18", "360p")
        assertEquals(listOf("18"), download().ids())

        pressRow("suggestion", "AV1, AAC, mp4, 184\u00A0MB")

        assertEquals(FormatSamples.video.suggestedFormats, download().formats)
    }

    private fun ticked(): List<String> =
        compose.onAllNodes(isSelected() or isOn()).fetchSemanticsNodes().map {
            it.config[SemanticsProperties.Text].first().text
        }

    // The whole page is in view.
    @Config(qualifiers = "w412dp-h4000dp")
    @Test
    fun `the suggested formats are not ticked twice`() {
        show()
        assertEquals("Only the suggestion", listOf("1080p60"), ticked())

        press("130\u00A0kbps")
        assertEquals("What it consists of", listOf("1080p60", "130\u00A0kbps"), ticked())
        assertEquals(FormatSamples.video.suggestedFormats, download().formats)

        press("No video")
        assertEquals(listOf("No video", "130\u00A0kbps"), ticked())
    }

    @Test
    fun `only the sound can be saved`() {
        show()

        pressRow("no video", "No video")

        compose.onNodeWithText("No video").assertIsSelected()
        assertEquals(listOf("140"), download().ids())
    }

    @Test
    fun `a video without any sound beside it cannot be left out`() {
        val silent = FormatSamples.picture("137", 1080, "avc1")
        show(
            FormatSamples.video.copy(
                formats = listOf(FormatSamples.both("18", 360), silent),
                requestedFormats = listOf(silent),
            ),
        )

        compose.onNode(hasScrollToKeyAction()).performScrollToKey("format 137")

        compose.onNodeWithText("No video").assertDoesNotExist()
    }

    @Test
    fun `all formats can be seen`() {
        show()
        compose.onNodeWithText("144p").assertDoesNotExist()

        pressRow("all VideoOnly", "Show all 18")
        compose.onNode(hasScrollToKeyAction()).performScrollToKey("format 160")

        compose.onNodeWithText("Show all 18").assertDoesNotExist()
        assertTrue(compose.onAllNodesWithText("144p").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `subtitles of the settings are chosen and can be taken away`() {
        settings[Subtitles.IsOn] = true
        show()
        assertEquals(listOf("en"), download().subtitles)

        pressRow("languages", "English")

        assertEquals(emptyList<String>(), download().subtitles)
        assertTrue(settings[Subtitles.IsOn])
    }

    @Test
    fun `languages are remembered only if somebody wants that and downloads`() {
        show()
        pressRow("languages", "German")
        download()
        assertFalse(settings[Subtitles.IsOn])

        pressRow("remember languages", "Use for other videos too")
        assertFalse(settings[Subtitles.IsOn])
        download()

        assertTrue(settings[Subtitles.IsOn])
        assertEquals("de", settings[Subtitles.Languages])
    }

    // With no language in the settings, the page marks the one that yt-dlp takes by itself.
    @Test
    fun `remembering one more language keeps the one that was marked`() {
        settings[Subtitles.IsOn] = true
        settings[Subtitles.Languages] = ""
        show()

        pressRow("languages", "German")
        pressRow("remember languages", "Use for other videos too")
        download()

        assertEquals("en,de", settings[Subtitles.Languages])
    }

    @Test
    fun `automatic subtitles come from the dialog`() {
        show()
        pressRow("all languages", "Automatic subtitles")
        press("English, original, automatic")
        press("Done")

        val choice = download()

        assertEquals(emptyList<String>(), choice.subtitles)
        assertEquals(listOf("en-orig"), choice.automaticSubtitles)
        compose.onNodeWithText("English, original, automatic").assertExists()
    }

    @Test
    fun `a part of the video can be entered and taken back`() {
        show()
        pressRow("part", "Download only a part")
        assertEquals(emptyList<VideoClip>(), download().clips)

        pressRow("clip", "Start")
        enter("Start", "130")
        enter("End", "245")
        press("Done")
        assertEquals(listOf(VideoClip(90, 165)), download().clips)

        pressRow("part", "Download only a part")
        assertEquals(emptyList<VideoClip>(), download().clips)
    }

    @Test
    fun `a time after the end of the video cannot be applied`() {
        show()
        pressRow("part", "Download only a part")
        pressRow("clip", "End")

        enter("End", "2000")

        compose.onNodeWithText("The video ends at 12:34").assertExists()
        compose.onNode(hasText("Done")).assertIsNotEnabled()

        enter("End", "1000")

        compose.onNode(hasText("Done")).assertIsEnabled()
    }

    // It can lie behind the button that has just closed the dialog for the times.
    @Test
    fun `the second one of two taps does not move the part`() {
        show()
        pressRow("part", "Download only a part")
        pressRow("clip", "Start")
        enter("End", "245")
        press("Done")
        // Away from the main action, which lies above the end of the list.
        compose.onNode(hasScrollToKeyAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, 10_000f)
        }
        val finger = Finger(compose)
        finger.letPass(400)

        val isEnd = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        val (start, end) = (0..1).map { finger.boundsOf(compose.onAllNodes(isEnd)[it]).center }
        // Closer to the start, so this is the one that a tap moves.
        val place = start + (end - start) / 3f
        finger.Touch(place).cancel()
        compose.waitForIdle()
        assertEquals(listOf(VideoClip(0, 165)), download().clips)

        finger.tap(place)
        compose.waitForIdle()
        assertNotEquals(listOf(VideoClip(0, 165)), download().clips)
    }

    @Test
    fun `chapters and a part exclude each other`() {
        show()
        pressRow("chapters", "Split into 8 chapters")
        assertTrue(download().splitByChapter)
        compose.onNodeWithText("Download only a part").assertIsNotEnabled()

        pressRow("chapters", "Split into 8 chapters")
        pressRow("part", "Download only a part")

        compose.onNodeWithText("Split into 8 chapters").assertIsNotEnabled()
    }

    @Test
    fun `the title can be changed`() {
        show()
        press(hasContentDescription("Rename"))
        compose
            .onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
            .performTextReplacement("Caves")
        press("Save")

        compose.onNodeWithText("Caves").assertExists()
        assertEquals("Caves", download().title)
    }

    @Test
    fun `the addresses of the chosen formats can be shared`() {
        show()

        pressRow("address", "Share direct links")

        val addresses = FormatSamples.video.suggestedFormats.map { it.url }
        assertEquals(addresses.joinToString("\n"), lastSharedText())
    }

    @Test
    fun `a long press shares the address of one format`() {
        show()

        compose.onNodeWithText("360p").performSemanticsAction(SemanticsActions.OnLongClick)
        compose.waitForIdle()

        assertEquals(FormatSamples.both("18", 360).url, lastSharedText())
    }

    @Test
    fun `everything stays as it is when the phone is turned`() {
        show()
        pressRow("format 18", "360p")
        pressRow("languages", "Dutch")
        pressRow("part", "Download only a part")
        pressRow("clip", "Start")
        enter("Start", "10")
        press("Done")
        val before = download()

        restoration.emulateSavedInstanceStateRestore()

        assertEquals(before, download())
        compose.onNode(hasScrollToKeyAction()).performScrollToKey("format 18")
        compose.onNodeWithText("360p").assertIsSelected()
    }

    @Test
    fun `a bare file can be downloaded without any choice`() {
        show(FormatSamples.file)

        compose.onNodeWithText("Video with sound").assertDoesNotExist()
        compose.onNode(hasContentDescription("Open picture")).assertDoesNotExist()
        assertEquals(FormatSamples.file.suggestedFormats, download().formats)
    }

    @Test
    fun `a single format is not shown twice`() {
        val only = FormatSamples.both("18", 360, megabytes = 39.0)
        show(FormatSamples.video.copy(formats = listOf(only), requestedFormats = listOf(only)))

        compose.onNodeWithText("360p").assertExists()
        compose.onNodeWithText("Video with sound").assertDoesNotExist()
        assertEquals(listOf(only), download().formats)
    }
}
