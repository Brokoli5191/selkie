package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChangingTextTest {
    @get:Rule val compose = createComposeRule()

    private var text by mutableStateOf(SHORT)

    private fun show(animations: AnimationLevel = AnimationLevel.Full) {
        compose.setContent {
            SelkieTheme(fakeSettings().apply { this[Appearance.Animations] = animations }) {
                Column(Modifier.width(200.dp).background(Color.White)) {
                    Box(Modifier.testTag("text")) { ChangingText(text, color = Color.Black) }
                    Box(Modifier.testTag("below").fillMaxWidth().height(20.dp))
                    Box(Modifier.testTag("still")) { DividingText(SHORT, color = Color.Black) }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun picture(tag: String): IntArray {
        val image = compose.onNodeWithTag(tag).captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    /** Where something begins that stands below the text, in each frame. */
    private fun below(frames: Int = 40): List<Float> =
        List(frames) {
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithTag("below").fetchSemanticsNode().boundsInRoot.top
        }

    @Test
    fun `what is below makes room without a jump`() {
        show()
        val before = compose.onNodeWithTag("below").fetchSemanticsNode().boundsInRoot.top

        text = LONG
        val way = listOf(before) + below()

        assertEquals("$way", way.sorted(), way)
        val room = way.last() - before
        assertTrue("$way", room > 0)
        assertTrue("$way", way.zipWithNext { a, b -> b - a }.max() < room / 4)
    }

    @Test
    fun `a screen reader only knows the new text`() {
        show()

        text = LONG
        below(frames = 4)

        // The other one never changes.
        compose.onAllNodesWithText(SHORT).assertCountEquals(1)
        compose.onAllNodesWithText(LONG).assertCountEquals(1)
    }

    /** Somebody who taps a button again and again gets one answer after the other. */
    @Test
    fun `texts can follow each other faster than they come in`() {
        show()

        val way = buildList {
            repeat(10) {
                text = if (text == LONG) SHORT else LONG
                addAll(below(frames = 5))
            }
        }

        val room = way.max() - way.min()
        val steps = way.zipWithNext { a, b -> b - a }
        assertTrue("$steps", steps.all { it in -room / 3..room / 3 })
        below()
        compose.onAllNodesWithText(LONG).assertCountEquals(0)
    }

    @Test
    fun `looks like any other text afterwards`() {
        show()
        for (next in listOf(LONG, SHORT)) {
            text = next
            below()
        }

        assertArrayEquals(picture("still"), picture("text"))
    }

    @Test
    fun `without animations it is there at once`() {
        show(AnimationLevel.Off)

        text = LONG
        val way = below(frames = 4)

        assertEquals("$way", 1, way.drop(1).distinct().size)
    }

    private companion object {
        const val SHORT = "Selkie is up to date"
        const val LONG =
            "Your phone is not connected to the internet. Look again when it is, and until " +
                "then nothing is lost."
    }
}
