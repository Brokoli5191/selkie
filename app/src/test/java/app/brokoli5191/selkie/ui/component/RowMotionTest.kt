package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RowMotionTest {
    @get:Rule val compose = createComposeRule()

    private var text by mutableStateOf<String?>(SHORT)
    private var hasRowBetween by mutableStateOf(false)

    private fun show() {
        compose.setContent {
            SelkieTheme {
                LazyColumn(Modifier.width(320.dp)) {
                    group {
                        row(key = "changing") { ActionRow("Changing", onClick = {}, text = text) }
                        if (hasRowBetween) row(key = "new") { ActionRow("New", onClick = {}) }
                        row(key = "below") { ActionRow("Below", onClick = {}) }
                    }
                    group {
                        row(key = "one") { ActionRow("One line", onClick = {}, text = SHORT) }
                        row(key = "more") { ActionRow("Several lines", onClick = {}, text = LONG) }
                        row(key = "none") { ActionRow("No text", onClick = {}) }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun boundsOf(row: String): Rect =
        compose.onNodeWithText(row, substring = true).fetchSemanticsNode().boundsInRoot

    private fun <T> eachFrame(frames: Int = 40, look: () -> T): List<T> =
        List(frames) {
            compose.mainClock.advanceTimeByFrame()
            look()
        }

    private fun assertGrowsSmoothly(heights: List<Float>) {
        val steps = heights.zipWithNext { a, b -> b - a }
        val way = abs(heights.last() - heights.first())
        assertTrue("$heights", way > 0)
        assertTrue("$heights", steps.all { it >= 0 } || steps.all { it <= 0 })
        assertTrue("$heights", steps.maxOf(::abs) < way / 4)
    }

    @Test
    fun `a row grows and shrinks together with its text`() {
        show()
        for (next in listOf(LONG, SHORT, null, LONG, null)) {
            val before = boundsOf("Changing").height
            text = next

            assertGrowsSmoothly(listOf(before) + eachFrame { boundsOf("Changing").height })
        }
    }

    @Test
    fun `whatever it said before, it is as high as any other row`() {
        show()
        for ((next, other) in
            listOf(LONG to "Several lines", null to "No text", SHORT to "One line")) {
            text = next
            val heights = eachFrame { boundsOf("Changing").height }

            assertEquals(boundsOf(other).height, heights.last())
        }
    }

    /** The list only tells it that something has grown when the frame is almost ready. */
    @Test
    fun `the row below is one frame late and no more`() {
        show()
        val gap = boundsOf("Below").top - boundsOf("Changing").bottom

        for (next in listOf(LONG, null)) {
            text = next
            val seen = eachFrame { boundsOf("Changing").bottom to boundsOf("Below").top }

            seen.zipWithNext { (before, _), (_, below) ->
                assertEquals("$seen", gap, below - before)
            }
            assertEquals(gap, seen.last().run { second - first })
        }
    }

    @Test
    fun `a row makes room for a new one bit by bit`() {
        show()
        val before = boundsOf("Below").top

        hasRowBetween = true
        val way = listOf(before) + eachFrame { boundsOf("Below").top }

        assertGrowsSmoothly(way)
    }

    private companion object {
        const val SHORT = "Nothing to do"
        const val LONG =
            "Your phone is not connected to the internet. Look again when it is, and until " +
                "then nothing is lost."
    }
}
