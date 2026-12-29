package app.brokoli5191.selkie.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.RowGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.hasLargeText
import app.brokoli5191.selkie.ui.theme.inset

/** A place in a group of rows. The rows in `Rows.kt` take their shape and color from it. */
@Immutable
class RowPlace internal constructor(internal val shapes: ListItemShapes, internal val color: Color)

/** Collects the rows of a group. */
class RowGroupScope internal constructor() {
    internal class Row(val key: Any?, val content: @Composable RowPlace.() -> Unit)

    internal val rows = mutableListOf<Row>()

    /** @param key lets the row move or fade when the rows of a list change */
    fun row(key: Any? = null, content: @Composable RowPlace.() -> Unit) {
        rows += Row(key, content)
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

/** The same on a sheet or in a dialog. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, rows: RowGroupScope.() -> Unit) {
    val group = RowGroupScope().apply(rows).rows
    Column(modifier) {
        group.forEachIndexed { index, row ->
            Column(Modifier.padding(bottom = if (index == group.lastIndex) 0.dp else RowGap)) {
                RowPlace(SelkieShapes.row(index, group.size), MaterialTheme.colorScheme.inset)
                    .(row.content)()
            }
        }
    }
}

/** What the rows below it are about. */
fun LazyListScope.heading(@StringRes text: Int, modifier: Modifier = Modifier) {
    item(contentType = Heading) { Heading(stringResource(text), modifier) }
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
 */
@Composable
fun Heading(text: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    if (hasLargeText) {
        Column(modifier) {
            Heading(text)
            Box(Modifier.padding(start = 8.dp)) { InlineButton(action, onAction) }
        }
    } else {
        Row(modifier) {
            Heading(text, Modifier.weight(1f).alignByBaseline())
            PlainButton(action, onAction, Modifier.alignByBaseline())
        }
    }
}

/** Fades in and out and moves with the springs of the theme. */
@Composable
fun LazyItemScope.animatedItem(): Modifier {
    val motion = MaterialTheme.motionScheme
    return Modifier.animateItem(
        fadeInSpec = motion.defaultEffectsSpec(),
        placementSpec = motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec(),
    )
}

private const val Heading = "heading"
private val GroupGap = 20.dp
