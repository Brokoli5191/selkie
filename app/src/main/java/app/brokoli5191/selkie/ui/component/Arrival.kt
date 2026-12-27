package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/**
 * A place for something that comes in without anybody asking for it, so a screen reader says it.
 * Nothing else jumps because of it.
 */
@Composable
internal fun Arrival(
    isHere: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val arrival = updateTransition(isHere)
    Box(modifier.announced(arrival.currentState && isHere)) {
        arrival.AnimatedVisibility(
            visible = { it },
            enter =
                expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit =
                shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            content()
        }
    }
}

/** The same for one thing at a time. */
@Composable
internal fun <T : Any> Arrival(
    item: T?,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val latest = latest(item)
    Arrival(isHere = item != null, modifier) { latest?.let { content(it) } }
}

/**
 * A screen reader says what is in this place when it changes, and also as soon as [isOn] becomes
 * true. That should not be before everything has arrived. While things are still moving, it would
 * say half of it, and what is on its way out once more.
 */
internal fun Modifier.announced(isOn: Boolean): Modifier = semantics {
    if (isOn) liveRegion = LiveRegionMode.Polite
}

/** What goes away stays the same as long as somebody can see it. */
@Composable
internal fun <T : Any> latest(item: T?): T? {
    val latest = remember { Latest<T>() }
    if (item != null) latest.item = item
    return latest.item
}

private class Latest<T> {
    var item: T? = null
}
