package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion

/**
 * A [text] that says something else now and then, for example how something went. See [Succession].
 */
@Composable
internal fun ChangingText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
) = Succession(text, modifier) { DividingText(it, color = color, style = style) }

/**
 * Something follows another thing of its kind at the same place: the old one leaves upwards, and
 * the new one comes up from below. What stands around them makes room in the meantime. A screen
 * reader only knows the new one.
 *
 * @param contentKey things with the same key are the same one with other content
 */
@Composable
internal fun <T> Succession(
    shown: T,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopStart,
    contentKey: (T) -> Any? = { it },
    content: @Composable (T) -> Unit,
) {
    val motion = LocalMotion.current
    val change = remember(motion) { Change(shown) }
    val isFirst = !change.hasBegun && contentKey(shown) == contentKey(change.state.currentState)
    // Most things never change, and they need nothing around them for that.
    if (isFirst || motion == Motion.None) {
        Box(modifier, alignment) { content(shown) }
        return
    }
    change.hasBegun = true
    // A frame later, because until then nobody has measured how large the old one is.
    LaunchedEffect(shown) { change.state.targetState = shown }
    val scheme = MaterialTheme.motionScheme
    val size = if (LocalIsSliding.current()) snap() else motion.rearranging<IntSize>()
    rememberTransition(change.state).AnimatedContent(
        modifier = modifier,
        transitionSpec = {
            (slideInVertically(scheme.defaultSpatialSpec()) { it / 2 } +
                    fadeIn(scheme.defaultEffectsSpec()))
                .togetherWith(
                    slideOutVertically(scheme.defaultSpatialSpec()) { -it / 2 } +
                        fadeOut(scheme.fastEffectsSpec()),
                )
                .using(SizeTransform(clip = false) { _, _ -> size })
        },
        contentAlignment = alignment,
        contentKey = contentKey,
    ) {
        Box(if (isLeaving) Modifier.clearAndSetSemantics {} else Modifier) { content(it) }
    }
}

private class Change<T>(start: T) {
    val state = MutableTransitionState(start)
    var hasBegun = false
}

private val AnimatedVisibilityScope.isLeaving: Boolean
    get() = transition.targetState == EnterExitState.PostExit
