package app.brokoli5191.selkie.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var input: InputModeManager

    private fun show(
        fontScale: Float = 1f,
        action: String? = null,
        onBack: (() -> Unit)? = {},
        direction: LayoutDirection = LayoutDirection.Ltr,
        dock: String? = null,
        rows: LazyListScope.() -> Unit = {
            group { rows((1..30).toList(), key = { it }) { ActionRow("Row $it", {}) } }
        },
    ) {
        compose.setContent {
            input = LocalInputModeManager.current
            WithLetters(fontScale, direction) {
                SelkieTheme {
                    Screen(
                        title = "Lighthouses",
                        onBack = onBack,
                        actions = { TextButton({}) { Text("In the bar") } },
                        mainAction = action?.let { { MainButton(it, onClick = {}) } },
                        dock = dock?.let { { MainButton(it, onClick = {}) } },
                        content = rows,
                    )
                }
            }
        }
    }

    @Composable
    private fun WithLetters(
        fontScale: Float,
        direction: LayoutDirection,
        content: @Composable () -> Unit,
    ) {
        val density = Density(LocalDensity.current.density, fontScale)
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalLayoutDirection provides direction,
            content = content,
        )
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
    fun `the last row stands above a dock`() {
        show(fontScale = 2f, dock = "Light all of them")

        scrollToTheEnd()

        val button = compose.onNodeWithText("Light all of them").getUnclippedBoundsInRoot()
        val row = compose.onNodeWithText("Row 30").getUnclippedBoundsInRoot()
        assertTrue("$row lies behind $button", row.bottom <= button.top)
    }

    @Test
    fun `nobody can tap a row behind the dock`() {
        val taps = mutableListOf<Int>()
        show(dock = "Light all of them") {
            group { rows((1..30).toList(), key = { it }) { ActionRow("Row $it", { taps += it }) } }
        }
        val button = compose.onNodeWithText("Light all of them").getUnclippedBoundsInRoot()

        compose.onRoot().performTouchInput {
            click(Offset(center.x, button.top.toPx() - 6.dp.toPx()))
            click(Offset(center.x, button.bottom.toPx() + 6.dp.toPx()))
        }
        assertEquals(emptyList<Int>(), taps)

        compose.onRoot().performTouchInput {
            click(Offset(center.x, button.top.toPx() - 40.dp.toPx()))
        }
        assertEquals(1, taps.size)
    }

    @Test
    @Config(qualifiers = "w780dp-h360dp-land")
    fun `a dock leaves a low window to the list`() {
        show(dock = "Light all of them")
        compose.onNodeWithText("Light all of them").assertDoesNotExist()

        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Light all of them"))

        compose.onNodeWithText("Light all of them").assertIsDisplayed()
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

    private val title
        get() = compose.onNodeWithText("Lighthouses")

    /** Where the title is on the screen, also if it is drawn smaller than it was measured. */
    private fun titleBounds() = title.fetchSemanticsNode().boundsInRoot

    /** Pulls the list without letting go. */
    private fun pull(distance: Dp) {
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            if (currentPosition() == null) {
                down(center)
                moveBy(Offset(0f, -viewConfiguration.touchSlop))
            }
            repeat(10) { moveBy(Offset(0f, -distance.toPx() / 10)) }
        }
        compose.waitForIdle()
    }

    private fun letGo() {
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            advanceEventTime(200)
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun `there is one title that moves into the bar and stays there`() {
        show()
        val large = titleBounds()
        assertTrue("$large", large.top > barHeight)

        pull(30.dp)
        val between = titleBounds()
        assertTrue("$between", between.top < large.top && between.height < large.height)
        assertTrue("$between", between.left > large.left)

        pull(100.dp)
        val small = titleBounds()
        assertTrue("$small", small.top > 0f && small.bottom < barHeight)
        assertEquals(barHeight / 2, small.center.y, 1f)
        letGo()

        scrollToTheEnd()
        assertEquals(small, titleBounds())
        title.assertIsDisplayed()
        assertFalse(compose.onNodeWithText("Row 1").isDisplayed())
    }

    private val barHeight
        get() = with(compose.density) { 64.dp.toPx() }

    @Test
    fun `a title does not stop halfway`() {
        show()
        val large = titleBounds()

        pull(20.dp)
        letGo()
        assertEquals(large, titleBounds())

        pull(60.dp)
        letGo()
        assertEquals(barHeight / 2, titleBounds().center.y, 1f)
    }

    // A screen reader goes on step by step, and a field makes room for the keyboard.
    @Test
    fun `a list stays where something other than a finger has scrolled it to`() {
        show()
        pull(20.dp)
        letGo()
        val large = titleBounds()

        val distance = with(compose.density) { 40.dp.toPx() }
        compose.onNode(hasScrollToIndexAction()).performSemanticsAction(
            SemanticsActions.ScrollBy,
        ) { scrollBy ->
            assertTrue(scrollBy(0f, distance))
        }
        compose.waitForIdle()

        val between = titleBounds()
        assertTrue("$between", between.top < large.top && between.center.y > barHeight / 2)
    }

    /** @param height of everything below the title, compared with the window */
    private fun showOneItem(height: Float) = show {
        item {
            Column(Modifier.fillParentMaxHeight(height)) {
                Spacer(Modifier.weight(1f))
                Text("The end")
            }
        }
    }

    @Test
    fun `a list that is only a little too long takes the title all the way`() {
        // Only the last line does not fit on the screen.
        showOneItem(0.92f)

        pull(200.dp)
        letGo()

        assertEquals(barHeight / 2, titleBounds().center.y, 1f)
        compose.onNodeWithText("The end").assertIsDisplayed()

        pull((-200).dp)
        letGo()
        assertTrue("${titleBounds()}", titleBounds().top > barHeight)
    }

    @Test
    fun `a list that fits does not move`() {
        showOneItem(0.6f)
        val large = titleBounds()

        pull(200.dp)
        letGo()

        assertEquals(large, titleBounds())
    }

    @Test
    fun `everything is mirrored from right to left`() {
        show(direction = LayoutDirection.Rtl)
        val window = compose.onRoot().fetchSemanticsNode().size.width
        val large = titleBounds()
        assertEquals(24.dp.value, (window - large.right) / compose.density.density, 0.5f)

        scrollToTheEnd()

        val small = titleBounds()
        assertEquals(56.dp.value, (window - small.right) / compose.density.density, 0.5f)
    }

    @Test
    fun `without a way back the title stands in the bar and only becomes smaller`() {
        show(onBack = null)
        val large = titleBounds()
        assertEquals(barHeight / 2, large.center.y, 1f)

        scrollToTheEnd()

        val small = titleBounds()
        assertEquals(large.left, small.left, 0.5f)
        assertEquals(large.center.y, small.center.y, 1f)
        assertTrue("$small", small.height < large.height * 0.7f)
    }

    @Test
    fun `a title over the content of a page is a heading as well`() {
        compose.setContent { SelkieTheme { ScreenFrame("Lighthouses", onBack = {}) {} } }

        compose.onNode(isHeading()).assertTextEquals("Lighthouses").assertIsDisplayed()
        assertEquals(barHeight / 2, titleBounds().center.y, 1f)
    }
}
