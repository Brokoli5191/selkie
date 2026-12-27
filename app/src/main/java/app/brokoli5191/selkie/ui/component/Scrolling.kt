package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import app.brokoli5191.selkie.ui.theme.Motion

/** Scrolls to the end. Whoever wants nothing to travel is there at once. */
suspend fun LazyListState.goToEnd(motion: Motion) {
    val last = layoutInfo.totalItemsCount - 1
    if (motion == Motion.Full) animateScrollToItem(last) else scrollToItem(last)
}

/** The same for a grid. */
suspend fun LazyGridState.goToEnd(motion: Motion) {
    val last = layoutInfo.totalItemsCount - 1
    if (motion == Motion.Full) animateScrollToItem(last) else scrollToItem(last)
}
