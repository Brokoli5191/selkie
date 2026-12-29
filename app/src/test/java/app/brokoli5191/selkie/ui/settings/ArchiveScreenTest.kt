package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.brokoli5191.selkie.download.ArchiveEntry
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ArchiveScreenTest {
    @get:Rule val compose = createComposeRule()

    private val otters = ArchiveItem(ArchiveEntry("youtube a"), "Otters")
    private val unknown = ArchiveItem(ArchiveEntry("vimeo 1"), null)
    private var state by mutableStateOf<ArchiveState?>(null)
    private val calls = mutableListOf<String>()

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(fakeSettings()) {
                ArchiveScreen(
                    state = state,
                    onSearch = { calls += "search '$it'" },
                    onImport = { calls += "import" },
                    onRemove = { calls += "remove ${it.entry.line}" },
                    onRemoveFound = { calls += "remove what was found" },
                    onBack = {},
                    snackbars = SnackbarHostState(),
                )
            }
        }
    }

    @Test
    fun `an entry can be removed with one tap`() {
        state = ArchiveState(listOf(otters, unknown), count = 2)

        compose.onNodeWithText("2 entries").assertExists()
        compose.onNodeWithText("1").assertExists()
        // Whoever cannot see the row hears what the button removes.
        compose.onNodeWithContentDescription("Remove 1").assertExists()
        compose.onNodeWithContentDescription("Remove Otters").performClick()

        assertEquals("remove youtube a", calls.last())
    }

    @Test
    fun `the archive does not get smaller while somebody looks for something`() {
        state = ArchiveState(emptyList(), count = 50_000, query = "seals")

        compose.onNodeWithText("50,000 entries").assertExists()
    }

    @Test
    fun `everything that was found is only removed after a question`() {
        state = ArchiveState(listOf(otters), count = 50_000, query = "otters")

        compose.onNodeWithContentDescription("Remove what was found").performClick()
        compose.onNodeWithText("Remove 1 entry?").assertExists()
        assertEquals(emptyList<String>(), calls.filter { it.startsWith("remove") })

        compose.onNodeWithText("Remove").performClick()
        assertEquals("remove what was found", calls.last())
        compose.onNodeWithText("Remove 1 entry?").assertDoesNotExist()
    }

    @Test
    fun `what somebody searches for arrives`() {
        state = ArchiveState(listOf(otters), count = 1)

        compose.onNode(hasSetTextAction()).performTextInput("sea")
        compose.waitForIdle()
        assertEquals("search 'sea'", calls.last())

        compose.onNodeWithContentDescription("Clear").performClick()
        compose.waitForIdle()
        assertEquals("search ''", calls.last())
    }

    @Test
    fun `without entries there is nothing to search and nothing to remove`() {
        compose.onNode(hasSetTextAction()).assertDoesNotExist()

        state = ArchiveState(emptyList(), count = 0)
        compose.waitForIdle()

        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Remove all").assertCountEquals(0)
        // Whoever comes from another app has something to import.
        compose.onNodeWithContentDescription("Import from clipboard").performClick()
        assertEquals("import", calls.last())
    }
}
