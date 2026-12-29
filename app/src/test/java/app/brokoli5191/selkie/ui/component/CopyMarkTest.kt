package app.brokoli5191.selkie.ui.component

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.brokoli5191.selkie.R
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CopyMarkTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var mark: CopyMark

    @Before
    fun show() {
        compose.setContent { mark = rememberCopyMark() }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun copy() {
        compose.runOnIdle { mark.copied() }
        // On a phone, this happens before the next frame.
        Snapshot.sendApplyNotifications()
    }

    private fun iconAfter(millis: Long): Int {
        compose.mainClock.advanceTimeBy(millis)
        return compose.runOnIdle { mark.icon }
    }

    @Test
    fun `there is a check mark for a moment after something was copied`() {
        assertEquals(R.drawable.ic_content_copy, iconAfter(2_000))

        copy()

        assertEquals(R.drawable.ic_check, iconAfter(100))
        assertEquals(R.drawable.ic_check, iconAfter(1_000))
        assertEquals(R.drawable.ic_content_copy, iconAfter(1_000))
    }

    @Test
    fun `whoever copies once more sees the check mark as long as the first time`() {
        copy()
        iconAfter(1_200)

        copy()

        assertEquals(R.drawable.ic_check, iconAfter(1_200))
        assertEquals(R.drawable.ic_content_copy, iconAfter(800))
    }
}
