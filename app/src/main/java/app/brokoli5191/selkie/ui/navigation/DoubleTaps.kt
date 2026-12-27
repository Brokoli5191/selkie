package app.brokoli5191.selkie.ui.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

/**
 * The second tap of a double tap does nothing if the first one has led to another page. It was
 * meant for the page before.
 */
internal fun Modifier.onePageForEachDoubleTap(controller: NavController): Modifier =
    pointerInput(controller) {
        var page: String? = null
        var place = Offset.Unspecified
        var end = 0L
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val current = controller.currentBackStackEntry?.id
            val isSecond =
                page != null &&
                    page != current &&
                    down.uptimeMillis - end <= viewConfiguration.doubleTapTimeoutMillis &&
                    (down.position - place).getDistance() <= 100.dp.toPx()
            // Only the finger that comes down, so that somebody can still scroll at once.
            if (isSecond) down.consume() else page = current
            place = down.position
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                end = event.changes.first().uptimeMillis
            } while (event.changes.any { it.pressed })
        }
    }
