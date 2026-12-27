package app.brokoli5191.selkie.ui.playlist

import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.state.ToggleableState

/** Adds the video at this [position], or takes it away. */
internal fun Set<Int>.toggle(position: Int): Set<Int> =
    if (position in this) this - position else this + position

/** Adds all [positions], or takes them away if none of them is missing. */
internal fun Set<Int>.toggleAll(positions: Set<Int>): Set<Int> =
    if (containsAll(positions)) this - positions else this + positions

/** How many of [positions] are chosen: all of them, some or none. */
internal fun Set<Int>.stateOf(positions: Set<Int>): ToggleableState =
    when (positions.count { it in this }) {
        0 -> ToggleableState.Off
        positions.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }

/** What is wrong with a range that somebody has typed. */
enum class RangeProblem {
    StartsAtZero,
    StartsAfterLast,
    EndsAfterLast,
    EndsBeforeStart,
    /** Everything between the two numbers is gone. */
    NothingThere,
}

/**
 * Says what is wrong with a range of numbers, or null if there is nothing wrong with what is there
 * so far. Both numbers belong to it.
 */
internal fun PlaylistVideos.problemWith(from: Int?, to: Int?): RangeProblem? =
    when {
        from == 0 -> RangeProblem.StartsAtZero
        from != null && from > all.size -> RangeProblem.StartsAfterLast
        to != null && to > all.size -> RangeProblem.EndsAfterLast
        from == null || to == null -> null
        to < from -> RangeProblem.EndsBeforeStart
        positionsBetween(from, to).isEmpty() -> RangeProblem.NothingThere
        else -> null
    }

internal fun PlaylistVideos.positionsBetween(from: Int, to: Int): Set<Int> =
    available.filterTo(LinkedHashSet()) { it in from..to }

/**
 * Writes "1-50,52-52". A list of hundreds of numbers would take too much of what Android can keep.
 */
internal val PositionsSaver: Saver<Set<Int>, String> =
    Saver(
        save = { positions ->
            val ranges = mutableListOf<IntRange>()
            positions.sorted().forEach {
                val last = ranges.lastOrNull()
                if (last != null && it == last.last + 1) ranges[ranges.lastIndex] = last.first..it
                else ranges += it..it
            }
            ranges.joinToString(",") { "${it.first}-${it.last}" }
        },
        restore = { text ->
            text.split(',').filter(String::isNotEmpty).flatMapTo(LinkedHashSet()) {
                val (first, last) = it.split('-').map(String::toInt)
                first..last
            }
        },
    )
