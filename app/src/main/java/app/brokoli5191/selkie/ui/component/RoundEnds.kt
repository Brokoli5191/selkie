package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import kotlin.math.abs

/**
 * For something that scrolls and goes on behind something else. What is in view of its cards ends
 * in a curve then, because a straight edge would leave them with sharp corners.
 *
 * @param color of the page around it
 * @param margins between the edges and the cards
 */
internal fun Modifier.roundEnds(
    ends: HiddenEnds,
    color: Color,
    margins: PaddingValues = PaddingValues(0.dp),
): Modifier = drawWithContent {
    drawContent()
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val start = margins.calculateStartPadding(layoutDirection).roundToPx()
    val end = margins.calculateEndPadding(layoutDirection).roundToPx()
    val left = (if (isLtr) start else end).toFloat()
    val right = size.width - if (isLtr) end else start
    // While only little is hidden, the first thing may still stand right at the edge.
    val radius = cardRadius()
    roundOff(color, left, right, edge = 0f, ends.above().toFloat().coerceAtMost(radius))
    roundOff(color, left, right, edge = size.height, -ends.below().toFloat().coerceAtMost(radius))
}

/** The same for what comes to its end behind this, for example a button below a list. */
internal fun Modifier.roundEndAbove(color: Color): Modifier = drawBehind {
    roundOff(color, left = 0f, right = size.width, edge = 0f, -cardRadius())
}

/** How much is out of view at both ends, in pixels. */
internal class HiddenEnds(val above: () -> Int, val below: () -> Int)

internal val ScrollState.hiddenEnds
    get() = HiddenEnds(above = { value }, below = { maxValue - value })

/** Only above, because what is below is behind something that has a [roundEndAbove]. */
internal val LazyListState.hiddenEnds
    get() =
        HiddenEnds(
            above = {
                if (firstVisibleItemIndex > 0) Int.MAX_VALUE else firstVisibleItemScrollOffset
            },
            below = { 0 },
        )

internal val LazyGridState.hiddenEnds
    get() =
        HiddenEnds(
            above = {
                if (firstVisibleItemIndex > 0) Int.MAX_VALUE else firstVisibleItemScrollOffset
            },
            below = {
                val last = layoutInfo.visibleItemsInfo.lastOrNull()
                when {
                    last == null -> 0
                    last.index < layoutInfo.totalItemsCount - 1 -> Int.MAX_VALUE
                    else -> last.offset.y + last.size.height - layoutInfo.viewportEndOffset
                }.coerceAtLeast(0)
            },
        )

private fun DrawScope.cardRadius(): Float = SelkieShapes.Card.topStart.toPx(size, this)

/**
 * Paints over the two corners at an [edge].
 *
 * @param depth how far the curves reach down from there, or up if it is negative
 */
private fun DrawScope.roundOff(
    color: Color,
    left: Float,
    right: Float,
    edge: Float,
    depth: Float,
) {
    if (depth == 0f) return
    val radius = abs(depth)
    val isAtTop = depth > 0
    val corners = Path()
    fun corner(x: Float, center: Float, sweep: Float) {
        corners.moveTo(x, edge)
        corners.lineTo(center, edge)
        corners.arcTo(
            rect = Rect(Offset(center, edge + depth), radius),
            startAngleDegrees = if (isAtTop) 270f else 90f,
            sweepAngleDegrees = sweep,
            forceMoveTo = false,
        )
        corners.close()
    }
    corner(left, center = left + radius, sweep = if (isAtTop) -90f else 90f)
    corner(right, center = right - radius, sweep = if (isAtTop) 90f else -90f)
    drawPath(corners, color)
}
