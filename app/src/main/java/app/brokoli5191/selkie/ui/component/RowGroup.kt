package app.brokoli5191.selkie.ui.component

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.RowGap
import app.brokoli5191.selkie.ui.theme.RowShapes
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.hasLargeText
import app.brokoli5191.selkie.ui.theme.inset

/** A place in a group of rows. The rows in `Rows.kt` take their shape and color from it. */
@Immutable
class RowPlace internal constructor(internal val shapes: RowShapes, internal val color: Color)

/** Collects the rows of a group. */
class RowGroupScope internal constructor() {
    internal class Row(
        val key: Any?,
        /** False for a row that has gone and folds up. */
        val isHere: Boolean = true,
        val content: @Composable RowPlace.() -> Unit,
    )

    internal val rows = mutableListOf<Row>()

    /**
     * @param key lets the row move or fade when the rows of a list change. On a page where some
     *   come and go, all of them need one, or the others jump.
     */
    fun row(key: Any? = null, content: @Composable RowPlace.() -> Unit) {
        rows += Row(key, content = content)
    }

    fun <T> rows(items: List<T>, key: ((T) -> Any)?, content: @Composable RowPlace.(T) -> Unit) {
        items.forEach { item -> row(key?.invoke(item)) { content(item) } }
    }
}

/** Rows that belong together. They lie next to each other like pebbles. */
fun LazyListScope.group(rows: RowGroupScope.() -> Unit) {
    val group = RowGroupScope().apply(rows).rows
    items(count = group.size, key = keysOf(group), contentType = { RowPlace::class }) { index ->
        val row = group[index]
        Column(
            modifier =
                (if (row.key == null) Modifier else animatedItem()).padding(
                    bottom = if (index == group.lastIndex) GroupGap else RowGap,
                ),
        ) {
            RowPlace(SelkieShapes.row(index, group.size), MaterialTheme.colorScheme.card)
                .(row.content)()
        }
    }
}

private fun keysOf(rows: List<RowGroupScope.Row>): ((Int) -> Any)? =
    if (rows.none { it.key != null }) null
    else { index -> rows[index].key ?: error("Either all rows of a group have a key or none") }

/** The same on a sheet or in a dialog. A row with a key unfolds there and folds up when it goes. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, rows: RowGroupScope.() -> Unit) {
    val group = withThoseThatGo(RowGroupScope().apply(rows).rows)
    val count = group.count { it.isHere }
    Column(modifier) {
        var index = 0
        group.forEachIndexed { position, row ->
            key(row.key ?: position) {
                val place =
                    RowPlace(
                        // What folds up keeps its place among the others.
                        shapes = SelkieShapes.row(index, if (row.isHere) count else count + 1),
                        color = MaterialTheme.colorScheme.inset,
                    )
                val gap by
                    animateDpAsState(
                        if (index == 0) 0.dp else RowGap,
                        animationSpec = heightMotion(),
                    )
                AnimatedVisibility(visible = row.isHere, enter = unfold(), exit = foldUp()) {
                    Column(Modifier.padding(top = gap)) {
                        place.(row.content)()
                    }
                }
            }
            if (row.isHere) index++
        }
    }
}

/** Rows that have gone stay at their place, as they were, so somebody can see them fold up. */
@Composable
private fun withThoseThatGo(rows: List<RowGroupScope.Row>): List<RowGroupScope.Row> {
    val last = remember { LastRows() }
    if (rows.none { it.key == null }) last.rows = rows.withGone(last.rows)
    return last.rows.ifEmpty { rows }
}

private class LastRows {
    var rows = emptyList<RowGroupScope.Row>()
}

private fun List<RowGroupScope.Row>.withGone(
    before: List<RowGroupScope.Row>,
): List<RowGroupScope.Row> {
    val all = toMutableList()
    var place = 0
    before.forEach { row ->
        val now = all.indexOfFirst { it.key == row.key }
        if (now == -1) all.add(place, RowGroupScope.Row(row.key, isHere = false, row.content))
        place = (if (now == -1) place else now) + 1
    }
    return all
}

/** What the rows below it are about. A list has each of them only once. */
fun LazyListScope.heading(@StringRes text: Int, modifier: Modifier = Modifier) {
    item(key = "heading $text", contentType = Heading) {
        Heading(stringResource(text), animatedItem().then(modifier))
    }
}

/** @param key lets the heading move or fade when the list changes */
fun LazyListScope.heading(text: String, key: Any) {
    item(key = key, contentType = Heading) { Heading(text, animatedItem()) }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) {
    DividingText(
        text = text,
        modifier =
            modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 10.dp).semantics {
                heading()
            },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
    )
}

/**
 * The same with a button that counts for all rows below it. Large text leaves no room for the two
 * in one line.
 *
 * @param action null if there is only [other]
 * @param other something else that counts for all of them, without words
 */
@Composable
fun Heading(
    text: String,
    action: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    other: @Composable () -> Unit = {},
) {
    if (hasLargeText && action != null) {
        Column(modifier) {
            Heading(text)
            Row(
                modifier = Modifier.padding(start = 8.dp),
                // The button is larger than its place.
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InlineButton(action, onAction)
                other()
            }
        }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Heading(text, Modifier.weight(1f).alignByBaseline())
            if (action != null) PlainButton(action, onAction, Modifier.alignByBaseline())
            other()
        }
    }
}

/** Fades in and out, and moves aside when others come or go. */
@Composable
fun LazyItemScope.animatedItem(): Modifier {
    val motion = curves
    val rearranging = LocalMotion.current.rearranging<IntOffset>()
    val step = with(LocalDensity.current) { LargestStep.roundToPx() }
    return Modifier.animateItem(
        fadeInSpec = motion.defaultEffectsSpec(),
        placementSpec = remember(rearranging, step) { GoingAlong(rearranging, step) },
        fadeOutSpec = motion.fastEffectsSpec(),
    )
}

/** Less than the height of anything that can come or go. */
private val LargestStep = 36.dp

private const val Heading = "heading"
private val GroupGap = 20.dp
