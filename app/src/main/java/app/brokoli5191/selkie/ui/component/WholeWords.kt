package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.brokoli5191.selkie.ui.theme.hasLargeText
import java.text.BreakIterator

/**
 * Large letters can make a single word wider than its place, and then it is torn apart anywhere.
 * With this the letters shrink until every word is whole, but never below their usual size.
 */
val TextStyle.wholeWords: TextAutoSize?
    @Composable
    @ReadOnlyComposable
    get() =
        if (hasLargeText) WholeWords(fontSize / LocalDensity.current.fontScale, fontSize) else null

private data class WholeWords(val smallest: TextUnit, val largest: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(
        constraints: Constraints,
        text: AnnotatedString,
    ): TextUnit {
        var size = largest
        while (size > smallest && performLayout(constraints, text, size).tearsWords()) {
            size = (size.value - 1).sp
        }
        return if (size > smallest) size else smallest
    }

    private fun TextLayoutResult.tearsWords(): Boolean {
        val places = BreakIterator.getLineInstance()
        places.setText(layoutInput.text.text)
        return (0 until lineCount - 1).any { !places.isBoundary(getLineEnd(it)) }
    }
}
