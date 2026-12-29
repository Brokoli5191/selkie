package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpringyTest {
    @get:Rule val compose = createComposeRule()

    private val interactions = MutableInteractionSource()
    private val press = PressInteraction.Press(Offset.Zero)

    private fun show(size: DpSize = DpSize(100.dp, 50.dp), motion: Motion = Motion.Full) {
        compose.setContent {
            CompositionLocalProvider(LocalMotion provides motion) {
                Box(Modifier.springy(interactions).size(size)) {
                    Box(Modifier.size(size).testTag("thing"))
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    /** How much narrower it is than usual, in dp. */
    private fun less(size: DpSize = DpSize(100.dp, 50.dp)): Float {
        val node = compose.onNodeWithTag("thing").fetchSemanticsNode()
        return with(node.layoutInfo.density) {
            size.width.value - node.boundsInRoot.width.toDp().value
        }
    }

    private fun lessOverTime(): List<Float> =
        List(40) {
            compose.mainClock.advanceTimeByFrame()
            less()
        }

    @Test
    fun `gives way below the finger and springs back`() {
        show()

        interactions.tryEmit(press)
        val down = lessOverTime()
        assertEquals(6f, down.last(), 0.1f)
        assertEquals(down.sorted(), down)

        interactions.tryEmit(PressInteraction.Release(press))
        val up = lessOverTime()
        assertTrue("It swings beyond its place", up.min() < -0.5f)
        assertEquals(0f, up.last(), 0.2f)
    }

    @Test
    fun `a short tap can be seen as well`() {
        show()

        interactions.tryEmit(press)
        interactions.tryEmit(PressInteraction.Release(press))

        assertTrue(lessOverTime().max() > 5f)
    }

    @Test
    fun `a wide row and a small button give way by the same length`() {
        val row = DpSize(320.dp, 72.dp)
        show(row)

        interactions.tryEmit(press)
        lessOverTime()

        assertEquals(6f, less(row), 0.1f)
    }

    @Test
    fun `nothing moves if somebody does not want that`() {
        show(motion = Motion.Reduced)

        interactions.tryEmit(press)
        interactions.tryEmit(PressInteraction.Release(press))

        assertEquals(List(40) { 0f }, lessOverTime())
    }
}
