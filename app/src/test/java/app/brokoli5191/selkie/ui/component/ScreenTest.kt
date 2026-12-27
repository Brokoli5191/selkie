package app.brokoli5191.selkie.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun show(fontScale: Float = 1f, action: String? = null) {
        compose.setContent {
            WithLetters(fontScale) {
                SelkieTheme {
                    Screen(
                        title = "Lighthouses",
                        onBack = {},
                        mainAction = action?.let { { MainButton(it, onClick = {}) } },
                    ) {
                        group { rows((1..30).toList(), key = { it }) { ActionRow("Row $it", {}) } }
                    }
                }
            }
        }
    }

    @Composable
    private fun WithLetters(fontScale: Float, content: @Composable () -> Unit) {
        val density = Density(LocalDensity.current.density, fontScale)
        CompositionLocalProvider(LocalDensity provides density, content = content)
    }

    private fun scrollToTheEnd() {
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("Row 30"))
        // Until now it may only show the edge of the row.
        list.performTouchInput { repeat(3) { swipeUp() } }
        compose.waitForIdle()
    }

    @Test
    fun `the last row comes out from behind the main action`() {
        val action = "Turn on every single lighthouse along the whole coast of Norway"
        show(fontScale = 2f, action)

        scrollToTheEnd()

        val button = compose.onNodeWithText(action).getUnclippedBoundsInRoot()
        val row = compose.onNodeWithText("Row 30").getUnclippedBoundsInRoot()
        assertTrue("This needs a button with several lines", button.bottom - button.top > 120.dp)
        assertTrue("$row lies behind $button", row.bottom <= button.top)
    }

    @Test
    fun `a wide main action stays inside of the window`() {
        val action = "Turn on every single lighthouse along the whole coast of Norway"
        show(action = action)

        val button = compose.onNodeWithText(action).getUnclippedBoundsInRoot()
        val window = compose.onRoot().getUnclippedBoundsInRoot()

        assertEquals(16f, button.left.value, 0.5f)
        assertEquals(16f, (window.right - button.right).value, 0.5f)
    }

    @Test
    fun `the bar gets the title as soon as the large one is gone`() {
        show()
        assertEquals(1, compose.onAllNodesWithTitle())

        scrollToTheEnd()

        assertTrue(compose.onNodeWithText("Lighthouses").isDisplayed())
        assertFalse(compose.onNodeWithText("Row 1").isDisplayed())
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTitle() =
        onAllNodes(hasText("Lighthouses")).fetchSemanticsNodes().size
}
