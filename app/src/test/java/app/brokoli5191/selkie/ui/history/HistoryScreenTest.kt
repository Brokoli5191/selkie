package app.brokoli5191.selkie.ui.history

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HistoryScreenTest {
    @get:Rule val compose = createComposeRule()

    private var state by mutableStateOf<HistoryState?>(null)
    private var search by mutableStateOf<TextFieldState?>(null)

    private fun show(state: HistoryState?) {
        this.state = state
        compose.setContent {
            SelkieTheme {
                HistoryScreen(this.state, search, nobody<HistoryActions>(), SnackbarHostState())
            }
        }
    }

    private fun find(entries: List<HistoryEntry>, words: String) =
        HistorySamples.state(entries, HistoryFilter(words))

    /** From the last lesson down to the first one, every other one is in Dutch. */
    private val many =
        List(5_000) {
            val number = 5_000 - it
            Samples.entry(number, "Lesson $number", if (number % 2 == 0) "Dutch" else "French")
        }

    private val list
        get() = compose.onNode(hasScrollToIndexAction())

    @Test
    fun `says nothing before it knows whether there is something`() {
        show(null)

        compose.onNodeWithText("All downloads").assertIsDisplayed()
        compose.onNodeWithText("No downloads yet").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search").assertDoesNotExist()
    }

    @Test
    fun `says what hides everything`() {
        fun find(filter: HistoryFilter) = HistorySamples.state(filter = filter)

        show(find(HistoryFilter("trumpet")))
        compose.onNodeWithText("Nothing found").assertIsDisplayed()

        // There is one, but it is a video.
        state = find(HistoryFilter("otters", type = MediaType.Audio))
        compose.onNodeWithText("Nothing found with this filter").assertIsDisplayed()

        state = find(HistoryFilter(type = MediaType.Image, website = "Bandcamp"))
        compose.onNodeWithText("Nothing matches this filter.").assertIsDisplayed()
    }

    @Test
    fun `builds only the rows in view of a long history`() {
        show(HistorySamples.state(many))
        val rows = hasContentDescription("More about", substring = true)

        list.performScrollToIndex(4_000)

        compose.onNodeWithText("Lesson 1002").assertIsDisplayed()
        assertTrue(compose.onAllNodes(rows).fetchSemanticsNodes().size < 20)
    }

    @Test
    fun `a search begins with the first thing that it finds`() {
        show(HistorySamples.state(many))
        search = TextFieldState()
        list.performScrollToIndex(3_000)
        compose.onNodeWithText("Lesson 2001").assertIsDisplayed()

        // The rows that were in view are still in the list, but far down.
        state = find(many, "dutch")
        compose.onNodeWithText("Lesson 5000").assertIsDisplayed()

        list.performScrollToIndex(1_000)
        state = find(many, "french")
        compose.onNodeWithText("Lesson 4999").assertIsDisplayed()
    }

    @Test
    fun `the title comes back with the end of a search`() {
        show(HistorySamples.state(many))
        search = TextFieldState()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithText("All downloads").assertDoesNotExist()

        search = null
        compose.waitForIdle()

        compose.onNodeWithText("All downloads").assertIsDisplayed()
        compose.onNodeWithText("Lesson 5000").assertIsDisplayed()
    }

    @Test
    fun `the field keeps its words while it goes, but not the keyboard`() {
        show(HistorySamples.state())
        search = TextFieldState()
        val field = compose.onNode(hasSetTextAction())
        field.assertIsFocused().performTextInput("otters")

        compose.mainClock.autoAdvance = false
        search = null
        repeat(5) {
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeByFrame()
        }
        field.assert(hasText("otters")).assertIsNotFocused()

        compose.mainClock.autoAdvance = true
        field.assertDoesNotExist()
    }

    @Test
    fun `the list stays where it is when a selection starts`() {
        show(HistorySamples.state(many))
        list.performScrollToIndex(3_000)
        compose.onNodeWithText("Lesson 2002").assertIsDisplayed()

        state = HistorySamples.state(many, chosen = setOf(2_002))
        compose.waitForIdle()

        compose.onNodeWithText("Lesson 2002").assertIsDisplayed()
        compose.onNodeWithText("1 selected").assertIsDisplayed()
    }

    @Test
    fun `only what is possible can be done with a selection`() {
        val entries = HistorySamples.entries.map { it.copy(url = "", sharedUrl = "") }
        show(HistorySamples.state(entries, chosen = setOf(12), withoutFiles = setOf(12)))

        compose.onNodeWithContentDescription("Share").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Download again").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Copy links").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Remove").assertIsEnabled()

        state =
            HistorySamples.state(
                entries = HistorySamples.entries,
                chosen = setOf(12, 11),
                withoutFiles = setOf(12),
            )
        compose.onNodeWithContentDescription("Share").assertIsEnabled()
        compose.onNodeWithContentDescription("Copy links").assertIsEnabled()
    }
}
