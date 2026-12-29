package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.counting

/**
 * A number like on a meter: only the digits that change move on, up if it grows and down if it
 * becomes less.
 *
 * @param text the number as it is written, with everything that belongs to it, for example "42 %"
 */
@Composable
internal fun RollingNumber(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle,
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
    Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
        text.forEachIndexed { index, sign ->
            // The last digit stays the last one when the number gets longer.
            key(text.length - index) { Digit(sign, meter, color, digits) }
        }
    }
}

@Composable
private fun Digit(sign: Char, meter: Meter, color: Color, style: TextStyle) {
    val shown = remember { MutableTransitionState(if (meter.hasChanged) EMPTY else sign) }
    shown.targetState = sign
    val motion = MaterialTheme.motionScheme
    rememberTransition(shown).AnimatedContent(
        transitionSpec = { rolls(motion, meter.isGrowing) },
    ) {
        Text(it.toString(), color = color, softWrap = false, style = style)
    }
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
private const val EMPTY = '\u2007'
