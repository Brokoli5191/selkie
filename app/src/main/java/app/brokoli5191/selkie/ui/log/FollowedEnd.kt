package app.brokoli5191.selkie.ui.log

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/**
 * Keeps the end of a log in view while it grows, for as long as somebody is looking at the end. As
 * soon as they scroll away from there, the list stays where it is.
 *
 * The [list] has one item for each row of the log and another one after them. This class has to be
 * its [NestedScrollConnection], which is how it learns about scrolling.
 */
@Stable
class FollowedEnd(
    private val list: LazyListState,
    isFollowing: MutableState<Boolean> = mutableStateOf(true),
) : NestedScrollConnection {
    private var isFollowing by isFollowing
    private var shown: LogText? = null

    /** Whether there is more below that nobody is looking at. */
    val isAway: Boolean
        get() = !isFollowing && list.canScrollForward

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (consumed.y != 0f) isFollowing = !list.canScrollForward
        return Offset.Zero
    }

    /**
     * Has to be called before the list is laid out with the new rows.
     *
     * @param isReading whether somebody is busy with what is in view, even if that is the end
     */
    fun onChange(text: LogText, isReading: Boolean) {
        val before = shown
        shown = text
        if (before != null) {
            val isAnotherLog = text.first - before.first >= before.rows.size
            val isAtEnd = isFollowing || isAnotherLog || !list.canScrollForward
            isFollowing = isAtEnd && !isReading
            if (!isFollowing) stay(gone = text.first - before.first)
        }
        showEnd()
    }

    /** The list is higher or lower than before. */
    fun onResize() = showEnd()

    fun goToEnd() {
        isFollowing = true
        showEnd()
    }

    private fun showEnd() {
        if (isFollowing) shown?.let { list.requestScrollToItem(it.rows.size) }
    }

    /** @param gone how many rows have vanished at the beginning */
    private fun stay(gone: Int) {
        // Up to there a list finds the place by itself, without taking it from under a finger.
        if (gone <= NEAR) return
        list.requestScrollToItem(
            index = (list.firstVisibleItemIndex - gone).coerceAtLeast(0),
            scrollOffset = list.firstVisibleItemScrollOffset,
        )
    }

    private companion object {
        /** How far a lazy list looks for the key of its first item after a change. */
        const val NEAR = 100
    }
}

@Composable
fun rememberFollowedEnd(list: LazyListState): FollowedEnd {
    val isFollowing = rememberSaveable { mutableStateOf(true) }
    return remember(list, isFollowing) { FollowedEnd(list, isFollowing) }
}
