package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Shows how many pages there are to swipe through. The dot of the page in view is longer, and it
 * grows and shrinks with the finger.
 */
@Composable
fun PageDots(pager: PagerState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val count = pager.pageCount
    Canvas(modifier.size(Dot * count + Gap * (count - 1) + Longer, Dot)) {
        val place = pager.currentPage + pager.currentPageOffsetFraction
        var start = 0f
        repeat(count) { page ->
            val share = (1f - abs(place - page)).coerceIn(0f, 1f)
            val width = (Dot + Longer * share).toPx()
            val isLtr = layoutDirection == LayoutDirection.Ltr
            drawRoundRect(
                color = lerp(colors.outlineVariant, colors.primary, share),
                topLeft = Offset(if (isLtr) start else size.width - start - width, 0f),
                size = Size(width, size.height),
                cornerRadius = CornerRadius(size.height / 2),
            )
            start += width + Gap.toPx()
        }
    }
}

private val Dot = 8.dp
private val Gap = 6.dp
private val Longer = 14.dp
