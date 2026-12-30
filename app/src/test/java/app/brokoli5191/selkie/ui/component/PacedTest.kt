package app.brokoli5191.selkie.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PacedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var value by mutableIntStateOf(0)
    private var shown = 0

    private fun show() {
        compose.setContent { shown = paced(value) }
        compose.mainClock.autoAdvance = false
    }

    /** What is there after each of these steps. */
    private fun count(steps: Int, millis: Long): List<Int> =
        List(steps) {
            compose.runOnUiThread {
                value++
                Snapshot.sendApplyNotifications()
            }
            compose.mainClock.advanceTimeBy(millis)
            shown
        }

    @Test
    fun `each number stays for a moment, and then comes the latest`() {
        show()

        assertEquals(listOf(1, 1, 3, 3, 3, 6, 6, 6, 9), count(9, millis = 320))
    }

    @Test
    fun `the last number always comes`() {
        show()
        count(3, millis = 100)
        assertEquals(1, shown)

        compose.mainClock.advanceTimeBy(READING_MILLIS)

        assertEquals(3, shown)
    }

    @Test
    fun `a clock does not miss a second`() {
        show()

        assertEquals((1..120).toList(), count(120, millis = 1_000))
    }
}
