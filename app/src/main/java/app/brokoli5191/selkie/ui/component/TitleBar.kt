package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.hasLargeText
import app.brokoli5191.selkie.ui.theme.screen
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The bar at the top of a screen. It also draws the title while that is still large and stands
 * below the bar. This way there is only one title, which becomes smaller while it moves up, and the
 * edge of the list does not cut it off.
 *
 * @param way null if the title always stands in the bar
 * @param alpha how much of a large title can be seen
 */
@Composable
internal fun TitleBar(
    title: String,
    navigation: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    way: TitleWay? = null,
    alpha: () -> Float = { 1f },
) {
    val background = MaterialTheme.colorScheme.screen
    val style =
        MaterialTheme.typography.displaySmallEmphasized.copy(textMotion = TextMotion.Animated)
    val barStyle = MaterialTheme.typography.titleLarge
    val canShrink = hasLargeText
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val margin = contentMargin() + 8.dp
    val lines = remember { TitleLines() }
    val change = titleChange(title, lines)
    Layout(
        contents =
            listOf(
                { Box { navigation() } },
                { Row(verticalAlignment = Alignment.CenterVertically, content = actions) },
                {
                    // The title in the bar, if the large one does not fit in there.
                    Text(
                        text = title,
                        modifier =
                            if (way == null) Modifier.semantics { heading() }
                            else Modifier.clearAndSetSemantics {},
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                        style = style,
                    )
                    if (way != null) {
                        Text(
                            text = title,
                            modifier = Modifier.semantics { heading() }.then(change),
                            autoSize = style.wholeWords,
                            onTextLayout = { lines.large = it },
                            style = style,
                        )
                    }
                },
            ),
        modifier =
            Modifier.fillMaxWidth()
                .drawBehind {
                    drawRect(background, alpha = if (way?.isInBar == true) way.progress else 1f)
                }
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                    ),
                )
                .semantics { isTraversalGroup = true }
                // Taps do not reach the rows that lie behind it.
                .pointerInput(Unit) {},
    ) { (navigationIcon, actionIcons, titles), constraints ->
        val width = constraints.maxWidth
        val height = BarHeight.roundToPx()
        val gap = 4.dp.roundToPx()
        val before = navigationIcon.single().measure(Constraints(maxWidth = width))
        val after = actionIcons.single().measure(Constraints(maxWidth = width))

        // Beside the arrow, and on a wide screen above the rows that begin further inside.
        val arrow = if (before.width == 0) 0 else before.width + 2 * gap
        val start = max(arrow, margin.roundToPx())
        val space = (width - start - after.width - 2 * gap).coerceAtLeast(0)
        val fullSize = style.fontSize.toPx()
        val textWidth = titles[0].maxIntrinsicWidth(Constraints.Infinity).coerceAtLeast(1)
        // The bar has room for one line. A long title gives up some of its large letters.
        val usualSize = barStyle.fontSize.toPx()
        val smallest = if (canShrink) barStyle.fontSize.value.dp.toPx() else usualSize
        val size = (space * fullSize / textWidth).coerceIn(smallest, usualSize) / fullSize

        fun measureLine() = titles[0].measure(Constraints(maxWidth = (space / size).roundToInt()))

        if (way == null) {
            val line = measureLine()
            return@Layout layout(width, height) {
                before.placeRelative(gap, (height - before.height) / 2)
                after.placeRelative(width - gap - after.width, (height - after.height) / 2)
                line.placeRelativeWithLayer(start, (height - line.height) / 2) {
                    transformOrigin = TransformOrigin(if (isLtr) 0f else 1f, 0.5f)
                    scaleX = size
                    scaleY = size
                }
            }
        }

        val largeStart = margin.roundToPx()
        val largeEnd = if (way.isInBar) after.width + 2 * gap else largeStart
        val large =
            titles[1].measure(
                Constraints(maxWidth = (width - largeStart - largeEnd).coerceAtLeast(0)),
            )
        val largeTop =
            if (way.isInBar) ((height - large.height) / 2).coerceAtLeast(0)
            else height + 8.dp.roundToPx()
        val center = (lines.large.getLineTop(0) + lines.large.getLineBottom(0)) / 2
        val largeSize = lines.large.layoutInput.style.fontSize.toPx() / fullSize
        val fits = lines.large.lineCount == 1 && textWidth * size <= space + 1
        val line = if (fits) null else measureLine()

        way.room = if (way.isInBar) max(height, large.height) else largeTop + large.height - height
        way.path =
            TitlePath(
                aside = (start - largeStart).toFloat(),
                up = largeTop + center - height / 2f,
                size = size / largeSize,
                length = TitleGap.roundToPx() + if (way.isInBar) 0f else way.room.toFloat(),
            )
        layout(width, height) {
            before.placeRelative(gap, (height - before.height) / 2)
            after.placeRelative(width - gap - after.width, (height - after.height) / 2)

            fun GraphicsLayerScope.follow(center: Float, textHeight: Int, size: Float) {
                transformOrigin = TransformOrigin(if (isLtr) 0f else 1f, center / textHeight)
                translationX = if (isLtr) way.aside else -way.aside
                translationY = -way.up
                scaleX = way.size * size
                scaleY = way.size * size
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            large.placeRelativeWithLayer(largeStart, largeTop) {
                follow(center, large.height, size = 1f)
                // A screen reader passes over what cannot be seen at all.
                val part = if (line == null) 1f else 2f - 3f * way.progress
                this.alpha = alpha() * part.coerceIn(0.001f, 1f)
            }
            // The letters of the first line lie on top of each other, so nobody sees the change.
            line?.placeRelativeWithLayer(
                largeStart,
                (largeTop + center - line.height / 2f).roundToInt(),
            ) {
                follow(line.height / 2f, line.height, size = largeSize)
                this.alpha = (3f * way.progress).coerceAtMost(1f)
            }
        }
    }
}

/**
 * Lets another large title take the place of this one softly. A number in it can change as often as
 * it likes without that.
 */
@Composable
private fun titleChange(title: String, lines: TitleLines): Modifier {
    val motion = curves
    val color = LocalContentColor.current
    val words = title.filterNot(Char::isDigit)
    val before = remember(words) { lines.largeOrNull }
    val arrival = remember(words) { Animatable(if (before == null) 1f else 0f) }
    LaunchedEffect(arrival) { arrival.animateTo(1f, motion.defaultEffectsSpec()) }
    if (before == null) return Modifier
    return Modifier.drawBehind {
            val end =
                if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - before.size.width
            if (arrival.value < 1f) {
                drawText(before, color, Offset(end, 0f), alpha = 1f - arrival.value)
            }
        }
        .graphicsLayer {
            alpha = arrival.value
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
}

/** What the title above a list has become. It is there as soon as the text has been measured. */
private class TitleLines {
    var largeOrNull: TextLayoutResult? = null
        private set

    var large: TextLayoutResult
        get() = checkNotNull(largeOrNull)
        set(value) {
            largeOrNull = value
        }
}

/** The space between a large title and what comes below it. */
internal val TitleGap = 24.dp

internal val BarHeight = 64.dp
