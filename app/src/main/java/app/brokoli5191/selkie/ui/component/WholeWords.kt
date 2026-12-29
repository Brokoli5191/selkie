package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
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
        if (!hasLargeText) null
        // Large letters grow less than small ones, so dividing by the scale would be too much.
        else with(LocalDensity.current) { WholeWords(fontSize.value.dp.toSp(), fontSize) }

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
}

/**
 * In a narrow place, even letters of the usual size can be too large for a long word. Here they
 * keep their size, and the word is divided between two syllables. Android would divide others as
 * well, only to fill the lines, so it may do that only if a word does not fit.
 */
@Composable
internal fun DividingText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    // In an address, a hyphen would look like a part of it.
    val canDivide = '/' !in text
    var isTorn by remember(text, LocalWindowInfo.current.containerSize) { mutableStateOf(false) }
    Text(
        text = text,
        modifier = modifier,
        color = color,
        textAlign = textAlign,
        onTextLayout = if (canDivide) ({ if (it.tearsWords()) isTorn = true }) else null,
        style = if (canDivide && isTorn) style.copy(hyphens = Hyphens.Auto) else style,
    )
}

private fun TextLayoutResult.tearsWords(): Boolean {
    if (lineCount == 1) return false
    val places = BreakIterator.getLineInstance()
    places.setText(layoutInput.text.text)
    return (0 until lineCount - 1).any { !places.isBoundary(getLineEnd(it)) }
}
