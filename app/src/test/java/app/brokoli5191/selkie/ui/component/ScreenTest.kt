package app.brokoli5191.selkie.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.showKeyboard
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
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var input: InputModeManager

    private fun show(
        fontScale: Float = 1f,
        action: String? = null,
        onBack: (() -> Unit)? = {},
        rows: LazyListScope.() -> Unit = {
            group { rows((1..30).toList(), key = { it }) { ActionRow("Row $it", {}) } }
        },
    ) {
        compose.setContent {
            input = LocalInputModeManager.current
            WithLetters(fontScale) {
                SelkieTheme {
                    Screen(
                        title = "Lighthouses",
                        onBack = onBack,
                        actions = { TextButton({}) { Text("In the bar") } },
                        mainAction = action?.let { { MainButton(it, onClick = {}) } },
                        content = rows,
                    )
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
    fun `whatever gets the focus is between the bar and the main action`() {
        show(action = "Save")
        checkFocus()
    }

    @Test
    fun `the same is true if the title stands in the bar from the beginning`() {
        show(action = "Save", onBack = null)
        checkFocus()
    }

    /** Goes down and up again with the arrow keys, which is how a keyboard and a remote do it. */
    @OptIn(ExperimentalTestApi::class)
    private fun checkFocus() {
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithText("Row 1").requestFocus()
        fun go(key: Key, rows: IntProgression) = rows.forEach { row ->
            compose.onNode(isFocused()).performKeyInput { pressKey(key) }
            val focused = compose.onNodeWithText("Row $row").assertIsFocused()
            val place = focused.getUnclippedBoundsInRoot()
            val bar = compose.onNodeWithText("In the bar").getUnclippedBoundsInRoot()
            val button = compose.onNodeWithText("Save").getUnclippedBoundsInRoot()
            assertTrue("Row $row at $place lies behind $bar", place.top >= bar.bottom)
            assertTrue("Row $row at $place lies behind $button", place.bottom <= button.top)
        }
        go(Key.DirectionDown, 2..30)
        go(Key.DirectionUp, 29 downTo 1)
    }

    @Test
    fun `a text field moves out of the way of the keyboard`() {
        show(action = "Save") {
            group {
                rows((1..8).toList(), key = { it }) { ActionRow("Row $it", {}) }
                row("name") { PlainRow { TextInput(rememberTextFieldState(), label = "Name") } }
            }
        }
        compose.onNode(hasSetTextAction()).requestFocus()

        compose.runOnUiThread { compose.activity.showKeyboard() }

        val field = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        val button = compose.onNodeWithText("Save").getUnclippedBoundsInRoot()
        val window = compose.onRoot().getUnclippedBoundsInRoot()
        assertTrue("$button has to be above the keyboard", button.bottom < window.bottom - 300.dp)
        assertTrue("$field lies behind $button", field.bottom <= button.top)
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
