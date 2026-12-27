package app.brokoli5191.selkie.ui.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

/**
 * The second tap of a double tap does nothing if the first one has led to another page. It was
 * meant for the page before.
 */
internal fun Modifier.onePageForEachDoubleTap(controller: NavController): Modifier =
    onePageForEachDoubleTap(controller, reach = 100.dp) { controller.currentBackStackEntry?.id }

/**
 * @param reach how far apart the two taps can be. On a sheet that grows, the place of the finger is
 *   another one without having moved.
 * @param shown the page that is there now
 */
internal fun Modifier.onePageForEachDoubleTap(key: Any, reach: Dp, shown: () -> Any?): Modifier =
    pointerInput(key) {
        var page: Any? = null
        var place = Offset.Unspecified
        var end = 0L
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val current = shown()
            val isSecond =
                page != null &&
                    page != current &&
                    down.uptimeMillis - end <= viewConfiguration.doubleTapTimeoutMillis &&
                    (down.position - place).getDistance() <= reach.toPx()
            // Only the finger that comes down, so that somebody can still scroll at once.
            if (isSecond) down.consume() else page = current
            place = down.position
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                end = event.changes.first().uptimeMillis
            } while (event.changes.any { it.pressed })
        }
    }
