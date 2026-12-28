package app.brokoli5191.selkie.ui.component

import android.content.Context
import android.os.Build.VERSION_CODES
import android.os.SystemClock
import android.view.KeyboardShortcutGroup
import android.view.Menu
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Makes one tap of a double tap. The first one has done what somebody wanted, and by the time of
 * the second one something else can be below the finger: another page, the next row of a list, or
 * the space around a dialog, where a tap closes it.
 *
 * @param content everything in a window. Each one needs this, because the two taps can hit
 *   different ones.
 */
@Composable
internal fun DoubleTapsCountOnce(content: @Composable () -> Unit) {
    val dialog = LocalView.current.parent as? DialogWindowProvider
    val window = dialog?.window ?: LocalActivity.current?.window
    if (window != null) {
        DisposableEffect(window) {
            val callback = window.callback
            window.callback = OneTapOfTwo(callback, window.context)
            onDispose { window.callback = callback }
        }
    }
    Box(Modifier.nestedScroll(Scrolls), propagateMinConstraints = true) { content() }
}

/**
 * Hears from every list when a finger moves it, and also when it only stops it. Whoever does that
 * has not tapped on anything yet, so the next tap is the first one.
 */
private object Scrolls : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) Taps.forget()
        return Offset.Zero
    }
}

/** For what does something of its own with a second tap, such as a text that can be selected. */
internal fun Modifier.countsEveryTap(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                Taps.forget()
            }
        }
    }

/** What the finger has done last, in whatever window of the app that was. */
internal object Taps {
    private val pause = ViewConfiguration.getDoubleTapTimeout()

    /** Where the finger has come down. */
    private var place = Offset.Zero

    /** Whether it has stayed near there. */
    private var isTap = false

    /** When the last tap ended, or null if the next one counts in any case. */
    private var last: Long? = null
    private var isSecond = false

    /** Whether the touch that a window gets right now ends without having counted. */
    var isCancelled = false

    private fun MotionEvent.isAt(place: Offset, reach: Float) =
        (Offset(rawX, rawY) - place).getDistance() <= reach

    fun begin(event: MotionEvent, reach: Float) {
        isSecond =
            last?.let { event.eventTime - it in 0..pause } == true && event.isAt(place, reach)
        isTap = true
        place = Offset(event.rawX, event.rawY)
    }

    /** A finger that slips a little still taps, a button would see it that way too. */
    fun move(event: MotionEvent, reach: Float) {
        if (!event.isAt(place, reach)) isTap = false
    }

    /**
     * Returns whether it counts.
     *
     * @param opened when the window has been opened. Nobody can have seen yet what is in a new one,
     *   the tap was for what has opened it.
     */
    fun end(event: MotionEvent, opened: Long): Boolean {
        val isTooSoon = event.downTime - opened <= pause
        val counts = !isTap || !isSecond && !isTooSoon
        last = event.eventTime.takeIf { isTap && counts }
        return counts
    }

    /** Neither the last touch was a tap nor the one that is on now. */
    fun forget() {
        last = null
        isTap = false
    }
}

/** Sees what a finger does in a window before anything in there does. */
private class OneTapOfTwo(private val callback: Window.Callback, context: Context) :
    Window.Callback by callback {
    private val opened = SystemClock.uptimeMillis()

    // A second tap comes down close to the first one. Whoever quickly selects several rows hits
    // the next one, which is at least 48 dp away.
    private val reach = 32 * context.resources.displayMetrics.density

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> Taps.begin(event, reach)
            MotionEvent.ACTION_MOVE -> Taps.move(event, reach)
            // Until now it could have become a scroll or a long press, and both of them count.
            MotionEvent.ACTION_UP ->
                if (!Taps.end(event, opened)) event.action = MotionEvent.ACTION_CANCEL
        }
        Taps.isCancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
        try {
            return callback.dispatchTouchEvent(event)
        } finally {
            Taps.isCancelled = false
        }
    }

    // Kotlin does not pass these two on, because they have a default in Java.
    override fun onProvideKeyboardShortcuts(
        data: List<KeyboardShortcutGroup>?,
        menu: Menu?,
        deviceId: Int,
    ) = callback.onProvideKeyboardShortcuts(data, menu, deviceId)

    @RequiresApi(VERSION_CODES.O)
    override fun onPointerCaptureChanged(hasCapture: Boolean) =
        callback.onPointerCaptureChanged(hasCapture)
}
