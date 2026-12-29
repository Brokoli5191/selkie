package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** For what makes room for itself bit by bit when it comes in, so nothing around it jumps. */
@Composable
internal fun unfold(): EnterTransition =
    expandVertically(heightMotion()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec())

/** The same for what goes away. */
@Composable
internal fun foldUp(): ExitTransition =
    shrinkVertically(heightMotion()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())

/**
 * Something that is only there sometimes. It unfolds when it comes, and when it goes, it folds up
 * the way it was.
 */
@Composable
internal fun <T : Any> Unfolding(
    item: T?,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val isHere = item != null
    val change = remember { Coming(isHere) }
    val latest = latest(item)
    // Most things never change, and they need nothing around them for that.
    if (!change.hasBegun && change.state.currentState == isHere) {
        if (item != null) Box(modifier) { content(item) }
        return
    }
    change.hasBegun = true
    change.state.targetState = isHere
    AnimatedVisibility(change.state, modifier, enter = unfold(), exit = foldUp()) {
        if (latest != null) content(latest)
    }
}

private class Coming(isHere: Boolean) {
    val state = MutableTransitionState(isHere)
    var hasBegun = false
}

/** For everything on a sheet that gets higher or lower. */
@Composable
internal fun <T> heightMotion(): FiniteAnimationSpec<T> =
    if (LocalIsSliding.current()) snap() else MaterialTheme.motionScheme.defaultSpatialSpec()

/**
 * Whether the sheet around this is on its way. Material lets a sheet set out anew whenever its
 * height changes, so it would stand still for as long as something on it unfolds.
 */
internal val LocalIsSliding = staticCompositionLocalOf<() -> Boolean> { { false } }
