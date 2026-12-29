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
    val before = text.subSequence(0, selection.min)
    val after = text.subSequence(selection.max, text.length)
    if (CommandText(before.toString()).openQuote != null) {
        insert(option)
        return
    }
    val start = if (before.isEmpty() || before.last().isWhitespace()) "" else " "
    val end = if (after.isNotEmpty() && after.first().isWhitespace()) "" else " "
    insert(start + option + end)
}
