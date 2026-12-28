package app.brokoli5191.selkie.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.Finger
import app.brokoli5191.selkie.ui.details.MessageDialog
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DoubleTapsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val finger by lazy { Finger(compose) }
    private val tapped = mutableListOf<String>()
    private val pressed = mutableListOf<String>()
    private var isOpen by mutableStateOf(false)

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            SelkieTheme { DoubleTapsCountOnce(content) }
        }
        compose.waitForIdle()
        finger.letPass(400)
    }

    /** As high as the smallest button. */
    @Composable
    private fun Row(name: String, onTap: () -> Unit = { tapped += name }) {
        Box(
            Modifier.fillMaxWidth()
                .height(48.dp)
                .combinedClickable(onLongClick = { pressed += name }, onClick = onTap),
        ) {
            Text(name)
        }
    }

    private fun placeOf(name: String) = finger.boundsOf(compose.onNodeWithText(name)).center

    @Test
    fun `a double tap is one tap`() {
        show { Row("A") }
        for (pause in listOf(20L, 100L, 200L, 280L)) {
            finger.tapTwice(placeOf("A"), pause)
            finger.letPass(400)

            assertEquals("$pause ms", listOf("A"), tapped)
            tapped.clear()
        }
    }

    // Android itself takes 8 dp for a movement, but a button does not mind that.
    @Test
    fun `a finger that slips has tapped all the same`() {
        show { Row("A") }

        val place = placeOf("A")
        val slip = Offset(28 * compose.activity.resources.displayMetrics.density, 0f)
        for (slips in listOf(listOf(slip, Offset.Zero), listOf(Offset.Zero, slip))) {
            finger.quickly {
                slips.forEach {
                    finger.tap(place, it)
                    finger.letPass(100)
                }
            }
            finger.letPass(400)

            assertEquals(listOf("A"), tapped)
            tapped.clear()
        }
    }

    @Test
    fun `whoever takes the time taps as often as they want`() {
        show { Row("A") }

        repeat(3) {
            finger.tap(placeOf("A"))
            finger.letPass(320)
        }

        assertEquals(listOf("A", "A", "A"), tapped)
    }

    @Test
    fun `three quick taps are a double tap and another one`() {
        show { Row("A") }

        val place = placeOf("A")
        finger.quickly {
            repeat(3) {
                finger.tap(place)
                finger.letPass(100)
            }
        }

        assertEquals(listOf("A", "A"), tapped)
    }

    @Test
    fun `the row next to it counts at once`() {
        show {
            Column {
                Row("A")
                Row("B")
            }
        }

        val places = listOf(placeOf("A"), placeOf("B"))
        finger.quickly { places.forEach { finger.tap(it) } }

        assertEquals(listOf("A", "B"), tapped)
    }

    @Test
    fun `a list can be scrolled right after a tap`() {
        val list = LazyListState()
        showList(list)

        val place = placeOf("Row 8")
        var end = 0
        finger.quickly {
            finger.tap(place)
            fling(place)
            finger.letPass(16)
            end = list.firstVisibleItemIndex
        }

        assertEquals(listOf("Row 8"), tapped)
        assertTrue("The list has not moved", end > 0)
        assertTrue("It has stopped at once", list.firstVisibleItemIndex > end)
    }

    private fun showList(list: LazyListState = LazyListState()) = show {
        Screen(title = "Rows", listState = list) { items(100) { Row("Row $it") } }
    }

    /** Lets go while the finger is still moving. */
    private fun fling(place: Offset) {
        val touch = finger.Touch(place)
        repeat(6) {
            finger.letPass(16)
            touch.moveBy(Offset(0f, -60f))
        }
        touch.end()
    }

    @Test
    fun `a tap that stops a list is not the first one of two`() {
        val list = LazyListState()
        showList(list)

        val place = placeOf("Row 8")
        finger.quickly {
            fling(place)
            finger.letPass(100)
            assertTrue("It has stopped by itself", list.isScrollInProgress)
            finger.tap(place)
            assertEquals(emptyList<String>(), tapped)
            finger.letPass(100)
            finger.tap(place)
        }

        assertEquals(1, tapped.size)
    }

    @Test
    fun `the same goes for a list in a dialog`() {
        val list = LazyListState()
        show {
            CardDialog("Dialog", onDismiss = {}) {
                LazyColumn(Modifier.height(400.dp), list) { items(100) { Row("Row $it") } }
            }
        }

        val place = placeOf("Row 6")
        finger.quickly {
            fling(place)
            finger.letPass(100)
            assertTrue("It has stopped by itself", list.isScrollInProgress)
            finger.tap(place)
            assertEquals(emptyList<String>(), tapped)
            finger.letPass(100)
            finger.tap(place)
        }

        assertEquals(1, tapped.size)
    }

    @Test
    fun `a row counts right after a short way with the list`() {
        showList()

        val place = placeOf("Row 8")
        finger.quickly {
            val touch = finger.Touch(place)
            finger.letPass(16)
            touch.moveBy(Offset(0f, -60f))
            // It rests for a moment, so the list does not move any further.
            finger.letPass(200)
            touch.end()
            assertEquals(emptyList<String>(), tapped)
            finger.letPass(100)
            finger.tap(place)
        }

        assertEquals(1, tapped.size)
    }

    @Test
    fun `a row can be held right after a tap`() {
        show { Row("A") }

        val place = placeOf("A")
        finger.quickly {
            finger.tap(place)
            val touch = finger.Touch(place)
            finger.letPass(800)
            touch.end()
        }

        assertEquals(listOf("A"), tapped)
        assertEquals(listOf("A"), pressed)
    }

    @Test
    fun `a double tap in a text field selects a word`() {
        val text = TextFieldState("otters")
        show { TextInput(text) }

        val place = finger.boundsOf(compose.onNodeWithText("otters")).centerLeft + Offset(100f, 0f)
        finger.tapTwice(place, pause = 100)

        assertEquals(TextRange(0, 6), text.selection)
    }

    @Test
    fun `a double tap on an error message selects a word`() {
        show { MessageDialog("ERROR: HTTP Error 403: Forbidden", onDismiss = {}) }

        finger.tapTwice(compose.onNodeWithText("ERROR", substring = true), pause = 100)

        val isHandle =
            SemanticsMatcher("is at an end of what is selected") { node ->
                node.config.any { it.key.name == "SelectionHandleInfo" }
            }
        compose.onAllNodes(isHandle).assertCountEquals(2)
    }

    /** The dialog lies in the middle, and the row that opens it below that. */
    private fun showDialog() = show {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Row("Open") { isOpen = true }
        }
        if (isOpen) {
            CardDialog("Dialog", onDismiss = { isOpen = false }) { Text("Content") }
        }
    }

    @Test
    fun `a double tap opens a dialog and does not close it again`() {
        showDialog()
        for (pause in listOf(40L, 100L, 200L, 280L)) {
            finger.tapTwice(placeOf("Open"), pause)
            finger.letPass(400)
            assertTrue("$pause ms", isOpen)

            finger.tap(Offset(10f, 10f))
            finger.letPass(400)
            assertEquals("$pause ms", false, isOpen)
        }
    }

    // What has opened it can have been anywhere.
    @Test
    fun `nothing counts in a new window`() {
        showDialog()

        finger.quickly {
            isOpen = true
            finger.letPass(200)
            finger.tap(Offset(10f, 10f))
        }

        assertTrue(isOpen)
        compose.onNodeWithText("Content").assertIsDisplayed()
    }

    @Test
    fun `a double tap that closes a dialog does not reach what lies below`() {
        show {
            Box(Modifier.fillMaxSize().combinedClickable { tapped += "Below" })
            if (isOpen) {
                CardDialog(
                    title = "Dialog",
                    onDismiss = { isOpen = false },
                    confirm = { DialogButton("Save", onClick = { isOpen = false }) },
                ) {
                    Text("Content")
                }
            }
        }
        for (pause in listOf(40L, 100L, 200L, 280L)) {
            isOpen = true
            compose.waitForIdle()
            finger.letPass(400)

            finger.tapTwice(compose.onNodeWithText("Save"), pause)
            finger.letPass(400)

            assertEquals("$pause ms", false, isOpen)
            assertEquals("$pause ms", emptyList<String>(), tapped)
        }
    }
}
