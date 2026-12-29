package app.brokoli5191.selkie.ui.history

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.BackAction
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.contentMargin
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.screen

/**
 * A place to write instead of the title. It grows out of the magnifier and goes back into it. The
 * list below it follows every letter.
 */
@Composable
internal fun AnimatedVisibilityScope.SearchBar(
    words: TextFieldState,
    listState: LazyListState,
    onBack: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val focused = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val margin = contentMargin()
    val motion = curves
    val canGrow = LocalMotion.current == Motion.Full
    val part by
        transition.animateFloat({
            if (canGrow) motion.defaultSpatialSpec() else motion.defaultEffectsSpec()
        }) {
            if (it == EnterExitState.Visible) 1f else 0f
        }
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .graphicsLayer { alpha = (if (canGrow) 3 * part else part).coerceIn(0f, 1f) }
                .background(MaterialTheme.colorScheme.screen)
                // Taps do not reach what lies behind it.
                .pointerInput(Unit) {}
                .semantics { isTraversalGroup = true }
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                    ),
                )
                .padding(vertical = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.padding(start = 4.dp)) { BackAction(onBack) }
        TextInput(
            state = words,
            modifier =
                Modifier.padding(start = margin.coerceAtLeast(56.dp), end = margin)
                    .graphicsLayer {
                        clip = canGrow && part < 1f
                        shape = PartFromEnd(SelkieShapes.Field, part)
                    }
                    .focusRequester(focus),
            placeholder = stringResource(R.string.search),
            trailing =
                if (words.text.isEmpty()) null
                else {
                    {
                        IconAction(
                            icon = R.drawable.ic_close,
                            label = stringResource(R.string.history_clear_search),
                            onClick = { words.clearText() },
                        )
                    }
                },
            container = MaterialTheme.colorScheme.card,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { keyboard?.hide() },
        )
    }
    LaunchedEffect(focus) {
        // It also comes back after a selection, and then somebody wants to see the list.
        if (words.text.isEmpty()) focus.requestFocus()
    }
    val isLeaving = transition.targetState == EnterExitState.PostExit
    LaunchedEffect(isLeaving) { if (isLeaving) focused.clearFocus() }
    LaunchedEffect(listState, keyboard) {
        snapshotFlow { listState.isScrollInProgress }.collect { if (it) keyboard?.hide() }
    }
}

/** What there is of a wide thing when it has only begun to grow from its end. */
private class PartFromEnd(private val whole: Shape, private val part: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val hidden = (size.width - size.height).coerceAtLeast(0f) * (1f - part.coerceIn(0f, 1f))
        val outline =
            whole.createOutline(size.copy(width = size.width - hidden), layoutDirection, density)
        if (layoutDirection == LayoutDirection.Rtl || outline !is Outline.Rounded) return outline
        return Outline.Rounded(outline.roundRect.translate(Offset(hidden, 0f)))
    }
}
