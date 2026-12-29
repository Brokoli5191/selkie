package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.counting
import app.brokoli5191.selkie.ui.theme.curves
import java.text.BreakIterator

/**
 * A number like on a meter: only the digits that change move on, up if it grows and down if it
 * becomes less.
 *
 * @param text the number as it is written, with everything that belongs to it, for example "42 %"
 * @param style says as well at which side the lines end if there are several of them
 * @param wraps whether it is a sentence that may go on in the next line, between two of its words
 */
@Composable
internal fun RollingNumber(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle,
    wraps: Boolean = false,
) {
    val digits = style.counting()
    // Where one writes from right to left, the order of the signs is not that of the text.
    val canRoll =
        LocalMotion.current == Motion.Full && LocalLayoutDirection.current == LayoutDirection.Ltr
    if (!canRoll) {
        Text(text, modifier, color, style = digits)
        return
    }
    val meter = remember { Meter(text) }
    meter.show(text)
    val asOneText = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }
    if (wraps) {
        // A row would leave out the signs that it has no space for.
        FlowRow(
            modifier = asOneText,
            horizontalArrangement =
                if (style.textAlign == TextAlign.End) Arrangement.End else Arrangement.Start,
        ) {
            val words = text.words()
            words.forEachIndexed { index, word ->
                // Counted from the end like the signs, so that each of them stays where it is.
                key(words.size - index) { FlowRow { Signs(word, meter, color, digits, wraps) } }
            }
        }
    } else {
        Row(asOneText) { Signs(text, meter, color, digits, wraps) }
    }
}

/** Each word with what follows it. A line can end after each of them. */
internal fun String.words(): List<String> {
    val breaks = BreakIterator.getLineInstance()
    breaks.setText(this)
    val ends = generateSequence { breaks.next().takeIf { it != BreakIterator.DONE } }
    return (sequenceOf(0) + ends).zipWithNext { start, end -> substring(start, end) }.toList()
}

/** Each digit, because it turns on its own, and what stands between them. */
internal fun String.signs(): List<String> = Sign.findAll(this).map { it.value }.toList()

private val Sign = Regex("""\d|\D+""")

@Composable
private fun Signs(text: String, meter: Meter, color: Color, style: TextStyle, wraps: Boolean) {
    val signs = remember(text) { text.signs() }
    signs.forEachIndexed { index, sign ->
        // The last digit stays the last one when the number gets longer.
        key(signs.size - index) { Sign(sign, meter, color, style, wraps) }
    }
}

@Composable
private fun Sign(sign: String, meter: Meter, color: Color, style: TextStyle, wraps: Boolean) {
    val shown = remember { MutableTransitionState(if (meter.hasChanged) EMPTY else sign) }
    shown.targetState = sign
    val motion = curves
    rememberTransition(shown).AnimatedContent(
        modifier = Modifier.inItsWindow(),
        transitionSpec = { rolls(motion, meter.isGrowing) },
    ) {
        Text(it, color = color, softWrap = wraps, style = style)
    }
}

/**
 * Nobody sees a digit above or below its line, like on a meter. To the sides there is no edge,
 * because a word can get longer.
 */
private fun Modifier.inItsWindow() = drawWithContent {
    clipRect(left = -size.width, right = 2 * size.width) { this@drawWithContent.drawContent() }
}

/** Remembers the last number to tell where the digits have to go. */
private class Meter(private var text: String) {
    var isGrowing = true
        private set

    var hasChanged = false
        private set

    fun show(next: String) {
        if (next == text) return
        isGrowing = next.value() >= text.value()
        hasChanged = true
        text = next
    }

    /** Enough to compare two of them that are written the same way. */
    private fun String.value(): Long =
        filter(Char::isDigit).take(18).fold(0L) { all, digit -> all * 10 + digit.digitToInt() }
}

/** As wide as a digit. */
private const val EMPTY = "\u2007"
