@file:OptIn(ExperimentalMaterial3Api::class)

package app.brokoli5191.selkie.ui.component.experimental

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.component.DoubleTapsCountOnce
import app.brokoli5191.selkie.ui.component.LocalIsSliding
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.sheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Closes the sheet it was handed out by. */
@Stable
class SheetScope
internal constructor(
    private val state: SheetState,
    private val scope: CoroutineScope,
    private val onClosed: () -> Unit,
) {
    /** True from the moment the sheet starts to leave. A second tap must not count then. */
    var isClosing by mutableStateOf(false)
        private set

    /** Whether it is coming or going right now. Nothing is composed again because of that. */
    internal fun isSliding(): Boolean = Snapshot.withoutReadObservation {
        state.isAnimationRunning || !state.isVisible
    }

    /** Lets the sheet slide out, then does [after] and tells the owner that it is gone. */
    fun close(after: () -> Unit = {}) {
        if (isClosing) return
        isClosing = true
        scope
            .launch { state.hide() }
            .invokeOnCompletion {
                after()
                onClosed()
            }
    }
}

/**
 * Comes up from the bottom edge and lies above everything else. It slides in as soon as it is part
 * of the composition and has to leave it in [onClosed]. This is the only file that uses the sheets
 * of Material Design.
 */
@Composable
fun Sheet(
    onClosed: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (SheetScope) -> Unit,
) {
    val state =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    val closed by rememberUpdatedState(onClosed)
    val sheet = remember(state, scope) { SheetScope(state, scope) { closed() } }
    val motion = MaterialTheme.motionScheme
    val sheetMotion = SheetMotion(motion, canSlide = LocalMotion.current == Motion.Full)
    MaterialTheme(motionScheme = sheetMotion) {
        CompositionLocalProvider(LocalIndication provides RoundTouch) {
            ModalBottomSheet(
                onDismissRequest = onClosed,
                modifier = modifier,
                sheetState = state,
                shape = SelkieShapes.Sheet,
                containerColor = MaterialTheme.colorScheme.sheet,
            ) {
                CompositionLocalProvider(LocalIsSliding provides sheet::isSliding) {
                    // This theme also brings back the usual indication.
                    DoubleTapsCountOnce { MaterialTheme(motionScheme = motion) { content(sheet) } }
                }
            }
        }
    }
}

/** Whoever touches the handle sees a circle around it. Material would draw a rectangle there. */
private val RoundTouch = ripple(bounded = false, radius = 24.dp)

/**
 * A sheet has a longer way to go than most things. Material lets it leave with what is meant for
 * fading, which is still there when somebody wants fewer animations, and then the sheet would slide
 * nevertheless.
 */
private data class SheetMotion(private val scheme: MotionScheme, private val canSlide: Boolean) :
    MotionScheme by scheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = scheme.slowSpatialSpec()

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
        if (canSlide) scheme.defaultSpatialSpec() else snap()
}
