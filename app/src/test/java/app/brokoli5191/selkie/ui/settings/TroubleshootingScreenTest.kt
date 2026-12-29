package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TroubleshootingScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private val calls = mutableListOf<String>()
    private var leftovers by mutableStateOf(Leftovers(cache = 1_000, unfinished = 5_000_000))

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(settings) {
                TroubleshootingScreen(settings, leftovers, writingTo(calls), SnackbarHostState())
            }
        }
    }

    private fun row(text: String) =
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text)).let {
            compose.onNodeWithText(text)
        }

    @Test
    fun `every row does what it says`() {
        row("Update yt-dlp").performClick()
        row("Sign in to the website").performClick()
        row("Clear the cache").performClick()
        row("Detailed log").performClick()
        row("Copy versions").performClick()
        row("Report a problem with a website").performClick()
        row("Report a problem with Selkie").performClick()

        assertTrue(settings[Behavior.Verbose])
        assertEquals(
            listOf(
                "openUpdates",
                "openCookies",
                "emptyCache",
                "copyVersions",
                "reportWebsite",
                "reportApp",
            ),
            calls,
        )
    }

    @Test
    fun `unfinished files are only deleted after a question`() {
        row("Delete unfinished files").performClick()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<String>(), calls)

        row("Delete unfinished files").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertEquals(listOf("deleteUnfinished"), calls)
    }

    @Test
    fun `says that recordings stay which are not saved yet`() {
        val stay = hasText("Recordings that are not saved yet are kept.", substring = true)
        row("Delete unfinished files").performClick()
        compose.onNode(stay).assertDoesNotExist()

        leftovers = leftovers.copy(recordings = 5_000_000)
        compose.waitForIdle()
        compose.onNode(stay).assertExists()
    }

    @Test
    fun `where nothing is left there is nothing to do`() {
        val recordings = Leftovers(cache = 0, unfinished = 0, recordings = 5_000_000)
        for (nothing in listOf(Leftovers(cache = 0, unfinished = 0), recordings, Leftovers())) {
            leftovers = nothing
            compose.waitForIdle()

            row("Clear the cache").assertIsNotEnabled()
            row("Delete unfinished files").assertIsNotEnabled()
        }
    }
}
