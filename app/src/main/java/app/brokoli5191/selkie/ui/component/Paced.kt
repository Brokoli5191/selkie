package app.brokoli5191.selkie.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay

/**
 * A number that never stands still, at a pace at which somebody can read it: each [value] stays for
 * a moment, and then the latest one takes its place. Those in between are left out.
 */
@Composable
internal fun <T> paced(value: T): T {
    val latest by rememberUpdatedState(value)
    var shown by remember { mutableStateOf(value) }
    LaunchedEffect(Unit) {
        snapshotFlow { latest }
            .collect {
                if (it == shown) return@collect
                shown = it
                delay(READING_MILLIS)
            }
    }
    return shown
}

/** A little less than a second, because a clock must not miss any of them. */
internal const val READING_MILLIS = 900L
