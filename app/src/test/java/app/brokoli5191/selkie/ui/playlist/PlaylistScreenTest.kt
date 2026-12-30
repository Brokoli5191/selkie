package app.brokoli5191.selkie.ui.playlist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.playlist.PlaylistSamples.playlist
import app.brokoli5191.selkie.ui.playlist.PlaylistSamples.video
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaylistScreenTest {
    @get:Rule val compose = createComposeRule()

    private var chosen by mutableStateOf<Set<Int>?>(null)
    private var saved by mutableStateOf(emptySet<Int>())
    private var images by mutableStateOf(0)
    private var isAdding = false
    private val downloads = mutableListOf<List<Int>>()
    private val restoration by lazy { StateRestorationTester(compose) }

    private fun show(playlist: PlaylistResult) = restoration.setContent {
        SelkieTheme(fakeSettings()) {
            PlaylistScreen(
                playlist = playlist,
                chosen = chosen,
                onChoose = { change -> chosen = change(chosen) },
                onDownload = { downloads += it },
                onBack = {},
                saved = saved,
                images = images,
                onAddImages = { isAdding = true },
            )
        }
    }

    /** The main action can lie on top of a row, so this is no tap with a finger. */
    private fun press(what: SemanticsMatcher) {
        compose.onNode(what).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun press(text: String) = press(hasText(text))

    private fun pressRow(key: Any, text: String) {
        compose.onNode(hasScrollToKeyAction()).performScrollToKey(key)
        press(text)
    }

    private fun toTheTop() {
        compose.onNode(hasScrollToKeyAction()).performScrollToIndex(0)
    }

    private fun enter(label: String, text: String) {
        compose.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(text)
        compose.waitForIdle()
    }

    @Test
    fun `the images of the post can be added to the chosen videos`() {
        show(playlist(3))
        compose.onNodeWithText("Add the image from this post").assertDoesNotExist()

        images = 1
        pressRow("images", "Add the image from this post")

        assertTrue(isAdding)
        assertEquals("What the page shows is chosen now", setOf(1, 2, 3), chosen)
    }

    @Test
    fun `a short playlist is downloaded with a single tap`() {
        show(playlist(8))

        press("Download 8 videos")

        assertEquals(listOf((1..8).toList()), downloads)
    }

    @Test
    fun `single videos can be left out`() {
        show(playlist(8))

        pressRow(3, "Otters holding hands")
        press("Download 7 videos")

        assertEquals(listOf(listOf(1, 2, 4, 5, 6, 7, 8)), downloads)
    }

    @Test
    fun `what is on the phone already can be left out`() {
        saved = setOf(1, 3)
        show(PlaylistSamples.withLosses)
        compose.onNodeWithText("Download 4 videos").assertExists()

        pressRow("new", "Select only new ones")
        press("Download 2 videos")

        assertEquals(listOf(listOf(6, 7)), downloads)
    }

    @Test
    fun `there is nothing to leave out while all are new or somebody is searching`() {
        show(playlist(60))
        compose.onNodeWithText("Select only new ones").assertDoesNotExist()

        saved = setOf(3)
        compose.waitForIdle()
        compose.onNodeWithText("Select only new ones").assertExists()

        enter("Search in this playlist", "otters")
        compose.onNodeWithText("Select only new ones").assertDoesNotExist()
    }

    @Test
    fun `two taps count even if the page has not been drawn in between`() {
        show(playlist(8))
        compose.onNode(hasScrollToKeyAction()).performScrollToKey(4)
        val taps =
            listOf("Otters holding hands", "First snow on the Danube").map {
                compose.onNode(hasText(it)).fetchSemanticsNode().config[SemanticsActions.OnClick]
            }

        compose.runOnIdle { taps.forEach { it.action?.invoke() } }
        press("Download 6 videos")

        assertEquals(listOf(listOf(1, 2, 5, 6, 7, 8)), downloads)
    }

    @Test
    fun `nothing can be downloaded if nothing is chosen`() {
        show(playlist(8))

        pressRow("all", "Select all")

        compose.onNodeWithText("0 of 8 selected").assertIsOff()
        compose.onNodeWithText("Download").assertIsNotEnabled()

        press("Select all")

        compose.onNodeWithText("Download 8 videos").assertIsEnabled()
    }

    @Test
    fun `a screen reader says whether some are chosen`() {
        show(playlist(8))
        pressRow(3, "Otters holding hands")
        compose.onNodeWithText("Otters holding hands").assertIsOff()
        toTheTop()

        compose
            .onNodeWithText("Select all")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ToggleableState,
                    ToggleableState.Indeterminate,
                ),
            )
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
    }

    @Test
    fun `a video that is gone can be seen but not chosen`() {
        show(PlaylistSamples.withLosses)

        compose.onNodeWithText("Private video").assertIsNotEnabled().assertIsOff()
        press("Download 4 videos")

        assertEquals(listOf(listOf(1, 3, 6, 7)), downloads)
    }

    @Test
    fun `a range replaces what was chosen`() {
        show(playlist(24))
        pressRow("range", "Select a range")
        enter("From", "5")
        enter("To", "20")
        press("Select 16 videos")

        press("Download 16 videos")

        assertEquals(listOf((5..20).toList()), downloads)
    }

    @Test
    fun `a second range can be added`() {
        show(playlist(60))
        pressRow("range", "Select a range")
        compose.onNodeWithText("Keep what is already selected").assertDoesNotExist()
        enter("To", "3")
        press("Select 3 videos")

        press("Select a range")
        press("Keep what is already selected")
        enter("From", "59")
        enter("To", "60")
        press("Select 2 videos")
        press("Download 5 videos")

        assertEquals(listOf(listOf(1, 2, 3, 59, 60)), downloads)
    }

    @Test
    fun `the dialog says what is wrong`() {
        show(playlist(24))
        pressRow("range", "Select a range")

        enter("To", "48")
        compose.onNodeWithText("The playlist only has 24\u00A0videos").assertExists()
        compose.onNodeWithText("Select videos").assertIsNotEnabled()

        enter("From", "9")
        enter("To", "4")
        compose.onNodeWithText("This number is smaller than the first one").assertExists()

        enter("From", "0")
        compose.onNodeWithText("The first video has the number 1").assertExists()

        enter("From", "")
        compose.onNodeWithText("Select videos").assertIsNotEnabled()
        enter("From", "4 videos")
        compose.onNodeWithText("Select 1 video").assertIsEnabled()
    }

    @Test
    fun `the dialog knows that the pictures in a post have numbers as well`() {
        val videos = playlist(7).entries.orEmpty().map { it?.copy(type = null) }
        show(PlaylistResult(title = "Low tide", entries = listOf(null, null, null) + videos))
        pressRow("range", "Select a range")
        compose.onNodeWithText("The last video has the number 10").assertExists()

        enter("To", "9")
        compose.onNodeWithText("Select videos").assertDoesNotExist()
        enter("To", "11")
        compose.onNodeWithText("Select videos").assertIsNotEnabled()
        compose.onNodeWithText("The last video has the number 10").assertExists()
    }

    @Test
    fun `only a long playlist can be searched`() {
        show(playlist(20))

        compose.onNodeWithText("Search in this playlist").assertDoesNotExist()
    }

    @Test
    fun `select all is about what was found`() {
        show(playlist(60))
        enter("Search in this playlist", "otters")
        compose.onNodeWithText("Select a range").assertDoesNotExist()

        press("Select all results")
        press(hasContentDescription("Clear"))

        compose.onNodeWithText("8 of 60 selected").assertExists()
        press("Download 8 videos")
        assertEquals(listOf((3..60 step 8).toList()), downloads)
    }

    // Somebody can search for one thing after the other and take something of each.
    @Test
    fun `what a search hides stays selected and is not forgotten`() {
        show(playlist(60))
        enter("Search in this playlist", "otters")
        compose.onNodeWithText("0 of 8 selected").assertExists()
        press("Select all results")
        compose.onNodeWithText("8 of 8 selected").assertExists()

        enter("otters", "lanterns")

        compose.onNodeWithText("0 of 7 selected, 8 hidden").assertExists()
        press("Download 8 videos")
        assertEquals(listOf((3..60 step 8).toList()), downloads)
    }

    @Test
    fun `says when nothing was found`() {
        show(playlist(60))

        enter("Search in this playlist", "submarine")

        compose.onNodeWithText("Nothing found").assertExists()
        compose.onNodeWithText("Select all results").assertDoesNotExist()
    }

    @Test
    fun `the search stays when the phone is turned`() {
        show(playlist(60))
        pressRow(3, "Otters holding hands")
        toTheTop()
        enter("Search in this playlist", "otters")

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("1 of 8 selected").assertExists()
        press("Download 1 video")
        assertEquals(listOf(listOf(3)), downloads)
    }

    @Test
    fun `two thousand videos are only built as far as they are in view`() {
        show(playlist(*Array(2000) { video("Video number ${it + 1}") }))

        pressRow(1987, "Video number 1987")

        compose.onNodeWithText("Video number 1987").assertIsOn()
        assertTrue(compose.onAllNodes(isToggleable()).fetchSemanticsNodes().size < 20)
        press("Download 1 video")
        assertEquals(listOf(listOf(1987)), downloads)
    }

    @Test
    fun `a video without a title is called by its number`() {
        show(playlist(video(null), video("Lanterns")))

        compose.onNodeWithText("Video 1").assertIsOn()
    }

    @Test
    fun `an empty playlist says so`() {
        show(playlist())

        compose.onNodeWithText("This playlist is empty.").assertExists()
        assertTrue(compose.onAllNodesWithText("Select all").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Download").assertIsNotEnabled()
    }
}
