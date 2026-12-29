package app.brokoli5191.selkie.ui.command

import androidx.compose.foundation.text.input.TextFieldState
import app.brokoli5191.selkie.download.CommandText

/** The first line that is not empty. */
internal val String.firstLine: String
    get() = lineSequence().firstOrNull(String::isNotBlank).orEmpty().trim()

/** Puts [text] where the cursor is, or in place of what is selected. */
internal fun TextFieldState.insert(text: String) {
    val place = selection
    edit {
        replace(place.min, place.max, text)
        placeCursorBeforeCharAt(place.min + text.length)
    }
}

/** The same for an option. It gets a space on both sides unless it becomes part of a text. */
internal fun TextFieldState.insertOption(option: String) {
    val command = CommandText(text.substring(0, selection.min))
    if (command.openQuote != null) return insert(option)
    if (command.endsInComment) return addLine(option)
    val before = text.subSequence(0, selection.min)
    val after = text.subSequence(selection.max, text.length)
    val start = if (before.isEmpty() || before.last().isWhitespace()) "" else " "
    val end = if (after.isNotEmpty() && after.first().isWhitespace()) "" else " "
    insert(start + option + end)
}

/** In a comment, [text] would do nothing. So it comes below the line where the cursor is. */
private fun TextFieldState.addLine(text: String) = edit {
    val rest = asCharSequence().indexOf('\n', startIndex = selection.min)
    val end = if (rest < 0) length else rest
    replace(end, end, "\n$text")
    placeCursorBeforeCharAt(end + 1 + text.length)
}
