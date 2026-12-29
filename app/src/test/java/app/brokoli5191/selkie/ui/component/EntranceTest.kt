package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
class EntranceTest {
    @get:Rule val compose = createComposeRule()

    private fun show(motion: Motion) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalMotion provides motion) {
                val entrance = rememberEntrance()
                Column {
                    repeat(PARTS) {
                        Box(Modifier.entering(entrance, it).testTag("part $it").size(20.dp))
                    }
                }
            }
        }
    }

    /** How far each part is below its place, in dp. */
    private fun distances(): List<Float> =
        List(PARTS) {
            val node = compose.onNodeWithTag("part $it").fetchSemanticsNode()
            with(node.layoutInfo.density) { node.boundsInRoot.top.toDp().value - 20 * it }
        }

    @Test
    fun `the parts of a page come up one after the other`() {
        show(Motion.Full)
        assertTrue(distances().all { it > 40f })

        compose.mainClock.advanceTimeBy(200)
        val between = distances()
        assertEquals(between.sorted(), between)
        assertTrue("$between", between.first() < between.last() - 20f)

        compose.mainClock.advanceTimeBy(2_000)
        distances().forEach { assertEquals(0f, it, 0.1f) }
    }

    @Test
    fun `without motion everything is in its place at once`() {
        show(Motion.Reduced)

        distances().forEach { assertEquals(0f, it, 0.1f) }
    }

    private companion object {
        const val PARTS = 5
    }
}
