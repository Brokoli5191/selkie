package app.brokoli5191.selkie.ui.icon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReusableContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LivelyIconTest {
    @get:Rule val compose = createComposeRule()

    /** A list draws a row that comes into view with what is left of one that has gone. */
    private var row by mutableIntStateOf(0)

    private fun show(icon: @Composable () -> Unit) {
        compose.setContent { SelkieTheme { ReusableContent(row) { icon() } } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    /** The same for two pictures only if they are the same. */
    private fun picture(): Int {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        return pixels.buffer.contentHashCode()
    }

    private fun pass(millis: Long) {
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(millis)
    }

    @Test
    fun `an icon moves when what it is about changes`() {
        var value by mutableIntStateOf(0)
        show { LivelyIcon(R.drawable.ic_download, interactions = null, about = value) }
        val still = picture()

        value++
        pass(200)
        assertNotEquals(still, picture())
        pass(2_000)
        assertEquals(still, picture())
    }

    @Test
    fun `an icon in a row that looks like the one before it moves the first time as well`() {
        var value by mutableIntStateOf(0)
        show { LivelyIcon(R.drawable.ic_download, interactions = null, about = value) }
        val still = picture()

        row++
        pass(200)
        assertEquals(still, picture())

        value++
        pass(200)
        assertNotEquals(still, picture())
    }

    @Test
    fun `a check mark is not drawn again for the next row`() {
        var icon by mutableStateOf(R.drawable.ic_check)
        show { LivelyIcon(icon, interactions = null, isNew = icon == R.drawable.ic_check) }
        pass(2_000)

        icon = R.drawable.ic_download
        row++
        pass(100)
        val next = picture()
        pass(2_000)
        assertEquals(next, picture())
    }
}
