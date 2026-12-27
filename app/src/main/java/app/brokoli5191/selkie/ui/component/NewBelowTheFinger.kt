package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.delay

/**
 * True as long as the second tap of a double tap can still come. It was meant for what has opened
 * this, and not for something that has just come up below the finger.
 */
@Composable
internal fun rememberIsNew(): State<Boolean> {
    val doubleTap = LocalViewConfiguration.current.doubleTapTimeoutMillis
    return produceState(initialValue = true) {
        delay(doubleTap)
        value = false
    }
}

/** Only the finger that comes down does not count. Somebody can still scroll with it. */
internal fun Modifier.ignoringTaps(isOn: State<Boolean>): Modifier =
    pointerInput(isOn) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (isOn.value) down.consume()
        }
    }
