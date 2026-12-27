package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * For something that scrolls while other things lie on top of it. What gets the focus in there,
 * from a keyboard for example, scrolls to where it can be seen.
 *
 * @param top what covers the beginning, such as the bar
 * @param bottom what covers the end, such as the main action
 * @param content has to put everything it scrolls into [Uncovered]
 */
@Composable
fun Covered(top: Dp = 0.dp, bottom: Dp = 0.dp, content: @Composable (Uncovered) -> Unit) {
    val usual = LocalBringIntoViewSpec.current
    val density = LocalDensity.current
    val between =
        remember(top, bottom, density) {
            with(density) { Between(top = top.toPx(), bottom = bottom.toPx()) }
        }
    CompositionLocalProvider(LocalBringIntoViewSpec provides between) {
        content(remember(usual) { Uncovered(usual) })
    }
}

/** Nothing covers the end of a text field or of a row of chips, which scroll as well. */
class Uncovered internal constructor(private val usual: BringIntoViewSpec) {
    @Composable
    fun Content(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides usual, content = content)
    }

    fun list(scope: LazyListScope): LazyListScope =
        object : LazyListScope by scope {
            override fun item(
                key: Any?,
                contentType: Any?,
                content: @Composable LazyItemScope.() -> Unit,
            ) = scope.item(key, contentType) { Content { content() } }

            override fun items(
                count: Int,
                key: ((index: Int) -> Any)?,
                contentType: (index: Int) -> Any?,
                itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
            ) = scope.items(count, key, contentType) { Content { itemContent(it) } }
        }
}

private class Between(private val top: Float, private val bottom: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // With a keyboard in landscape there is hardly more than the main action.
        val end = bottom.coerceAtMost(containerSize / 2)
        return super.calculateScrollDistance(offset - top, size, containerSize - top - end)
    }
}
