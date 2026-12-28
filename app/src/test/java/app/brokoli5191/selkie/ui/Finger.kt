package app.brokoli5191.selkie.ui

import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.View
import android.view.WindowManager.LayoutParams
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import app.brokoli5191.selkie.ui.component.Taps
import java.time.Duration
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowChoreographer

/**
 * Touches the screen, and Android passes that on to a window. The functions of Compose only reach
 * what is in there, but neither the window itself nor the space around a dialog.
 */
class Finger(private val compose: AndroidComposeTestRule<*, ComponentActivity>) {
    private val clock = compose.mainClock

    private val screen: View
        get() = compose.activity.window.decorView

    init {
        // Another test may just have used it.
        Taps.forget()
    }

    /** Android puts a dialog into the middle of the screen, Robolectric does not. */
    private val View.corner: Offset
        get() = Offset((screen.width - width) / 2f, (screen.height - height) / 2f)

    /** The handles of a text field have windows as well, which let everything else through. */
    private val View.isModal: Boolean
        get() {
            val flags = (layoutParams as LayoutParams).flags
            return flags and
                (LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_NOT_FOCUSABLE) == 0
        }

    /** Where it is on the screen. */
    fun boundsOf(node: SemanticsNodeInteraction): Rect {
        val found = node.fetchSemanticsNode()
        val window = (found.root as ViewRootForTest).view.rootView
        return found.boundsInWindow.translate(window.corner)
    }

    /** Lets time pass, for Compose as well as for Android, in whole frames. */
    fun letPass(millis: Long) {
        val end = clock.currentTime + millis
        while (clock.currentTime < end) {
            val start = clock.currentTime
            clock.advanceTimeByFrame()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(clock.currentTime - start))
        }
    }

    /**
     * What happens in here takes as long as it says. Otherwise, the clock of Android jumps ahead by
     * each frame that a view asks for. In return, nothing in here can wait until all is quiet.
     */
    fun quickly(steps: () -> Unit) {
        compose.waitForIdle()
        clock.autoAdvance = false
        ShadowChoreographer.setPaused(true)
        steps()
        ShadowChoreographer.setPaused(false)
        // Android still waits for a frame.
        letPass(16)
        clock.autoAdvance = true
        compose.waitForIdle()
    }

    /** One of these for each finger that comes down. */
    inner class Touch(private var place: Offset) {
        private val start = SystemClock.uptimeMillis()

        init {
            send(MotionEvent.ACTION_DOWN)
        }

        fun moveBy(distance: Offset) {
            place += distance
            send(MotionEvent.ACTION_MOVE)
        }

        fun end() = send(MotionEvent.ACTION_UP)

        /** Android takes the touch back, for example because it has become a gesture. */
        fun cancel() = send(MotionEvent.ACTION_CANCEL)

        private fun send(action: Int) {
            // The one on top gets everything, also what is next to it.
            val window = WindowInspector.getGlobalWindowViews().last { it.isModal }
            val finger = PointerProperties().apply { toolType = MotionEvent.TOOL_TYPE_FINGER }
            val touch =
                PointerCoords().apply {
                    x = place.x
                    y = place.y
                    pressure = 1f
                    size = 1f
                }
            val event =
                MotionEvent.obtain(
                    start,
                    SystemClock.uptimeMillis(),
                    action,
                    1,
                    arrayOf(finger),
                    arrayOf(touch),
                    0,
                    0,
                    1f,
                    1f,
                    0,
                    0,
                    InputDevice.SOURCE_TOUCHSCREEN,
                    0,
                )
            event.offsetLocation(-window.corner.x, -window.corner.y)
            compose.runOnUiThread { window.dispatchTouchEvent(event) }
            event.recycle()
        }
    }

    /** @param slip how far it moves in the meantime */
    fun tap(place: Offset, slip: Offset = Offset.Zero) {
        val touch = Touch(place)
        letPass(16)
        if (slip != Offset.Zero) touch.moveBy(slip)
        touch.end()
        letPass(16)
    }

    fun tap(node: SemanticsNodeInteraction) {
        tap(boundsOf(node).center)
        compose.waitForIdle()
    }

    /**
     * Taps a second time at the same place, although something else may be there by then.
     *
     * @param pause between the two, in milliseconds
     */
    fun tapTwice(place: Offset, pause: Long) = quickly {
        tap(place)
        letPass(pause - 16)
        tap(place)
    }

    fun tapTwice(node: SemanticsNodeInteraction, pause: Long) =
        tapTwice(boundsOf(node).center, pause)
}
