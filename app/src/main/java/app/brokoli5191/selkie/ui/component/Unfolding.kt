package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** For what makes room for itself bit by bit when it comes in, so nothing around it jumps. */
@Composable
internal fun unfold(): EnterTransition =
    expandVertically(heightMotion()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec())

/** The same for what goes away. */
@Composable
internal fun foldUp(): ExitTransition =
    shrinkVertically(heightMotion()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())

/** For everything on a sheet that gets higher or lower. */
@Composable
internal fun <T> heightMotion(): FiniteAnimationSpec<T> =
    if (LocalIsSliding.current()) snap() else MaterialTheme.motionScheme.defaultSpatialSpec()

/**
 * Whether the sheet around this is on its way. Material lets a sheet set out anew whenever its
 * height changes, so it would stand still for as long as something on it unfolds.
 */
internal val LocalIsSliding = staticCompositionLocalOf<() -> Boolean> { { false } }
