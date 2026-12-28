package app.brokoli5191.selkie.ui

import android.os.SystemClock
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule

/**
 * A finger that swipes from an edge of the screen to go back, as Android reports it to the app. The
 * clock of the test has to stand still.
 */
class BackSwipe(
    private val compose: AndroidComposeTestRule<*, ComponentActivity>,
    private val edge: Int = BackEventCompat.EDGE_LEFT,
) {
    private val dispatcher = compose.activity.onBackPressedDispatcher
    private var progress = 0f

    private fun event() = BackEventCompat(touchX = 0f, touchY = 0f, progress, edge)

    init {
        compose.runOnUiThread { dispatcher.dispatchOnBackStarted(event()) }
        compose.mainClock.advanceTimeByFrame()
    }

    /** @param progress how far across the screen it should be when all [frames] are over */
    fun moveTo(progress: Float, frames: Int = 6) {
        val step = (progress - this.progress) / frames
        repeat(frames) {
            this.progress += step
            compose.runOnUiThread { dispatcher.dispatchOnBackProgressed(event()) }
            compose.mainClock.advanceTimeByFrame()
            SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + FRAME)
        }
    }

    fun letGo() = compose.runOnUiThread { dispatcher.onBackPressed() }

    fun changeMind() = compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }

    private companion object {
        const val FRAME = 16L
    }
}
