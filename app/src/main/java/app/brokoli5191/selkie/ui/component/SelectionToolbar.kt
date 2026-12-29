package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.text.numberText
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.counting

/**
 * What can be done with the chosen things of a list. It comes up with the first one and leaves with
 * the last one. Its place is the main action of a [Screen], in the middle.
 *
 * @param count how many are chosen
 * @param actions some [IconAction]s, no more than four or they do not fit on a small phone
 */
@Composable
fun SelectionToolbar(
    count: Int,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    val shownCount = latest(count.takeIf { it > 0 }) ?: 0
    val name = stringResource(R.string.selection)
    // Comes up as well if it only now gets its place.
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = count > 0
    AnimatedVisibility(
        visibleState = visibility,
        modifier = modifier,
        enter = comeUp(),
        exit = goDown(),
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { paneTitle = name },
            colors =
                FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                    toolbarContainerColor = MaterialTheme.colorScheme.primary,
                    toolbarContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            leadingContent = { ChosenCount(shownCount) },
            content = actions,
        )
    }
}

/** A screen reader says the number whenever it changes. */
@Composable
private fun ChosenCount(count: Int) {
    val description = stringResource(R.string.selected_item_count, count)
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = count,
        modifier =
            Modifier.widthIn(max = 80.dp).padding(start = 14.dp, end = 6.dp).clearAndSetSemantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
        transitionSpec = { rolls(motion, isGrowing = targetState > initialState) },
        contentAlignment = Alignment.Center,
    ) {
        val style = MaterialTheme.typography.titleLarge.counting()
        Text(
            text = numberText(it),
            // The buttons need their space, so a long number in large letters has to shrink.
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
            maxLines = 1,
            style = style,
        )
    }
}

/** Its place grows with it, so a message above it moves along. */
@Composable
private fun comeUp(): EnterTransition {
    val motion = MaterialTheme.motionScheme
    val fade = fadeIn(motion.defaultEffectsSpec())
    return if (LocalMotion.current != Motion.Full) fade
    else fade + expandVertically(motion.defaultSpatialSpec(), Alignment.Top, clip = false)
}

@Composable
private fun goDown(): ExitTransition {
    val motion = MaterialTheme.motionScheme
    val fade = fadeOut(motion.fastEffectsSpec())
    return if (LocalMotion.current != Motion.Full) fade
    else fade + shrinkVertically(motion.fastSpatialSpec(), Alignment.Top, clip = false)
}
