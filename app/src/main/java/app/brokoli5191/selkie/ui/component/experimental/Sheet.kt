@file:OptIn(ExperimentalMaterial3Api::class)

package app.brokoli5191.selkie.ui.component.experimental

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
    content: @Composable ColumnScope.(SheetScope) -> Unit,
) {
    val state =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    val closed by rememberUpdatedState(onClosed)
    val sheet = remember(state, scope) { SheetScope(state, scope) { closed() } }
    ModalBottomSheet(
        onDismissRequest = onClosed,
        modifier = modifier,
        sheetState = state,
        shape = SelkieShapes.Sheet,
        containerColor = MaterialTheme.colorScheme.sheet,
    ) {
        content(sheet)
    }
}
