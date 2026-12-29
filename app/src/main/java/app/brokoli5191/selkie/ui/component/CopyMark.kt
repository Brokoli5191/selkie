package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.brokoli5191.selkie.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

/**
 * The icon of something that copies. For a moment after that it is a check mark, so that somebody
 * sees where the finger is that it has worked.
 */
@Stable
internal class CopyMark {
    private var copies by mutableIntStateOf(0)
    private var isDone by mutableStateOf(false)

    @get:DrawableRes
    val icon: Int
        get() = if (isDone) R.drawable.ic_check else R.drawable.ic_content_copy

    fun copied() {
        copies++
    }

    suspend fun showEach() = snapshotFlow {
        copies
    }
        .drop(1)
        .collectLatest {
            isDone = true
            delay(1_500)
            isDone = false
        }
}

@Composable
internal fun rememberCopyMark(): CopyMark {
    val mark = remember { CopyMark() }
    LaunchedEffect(mark) { mark.showEach() }
    return mark
}
