package app.brokoli5191.selkie.ui.command

import androidx.compose.foundation.text.input.TextFieldState

/**
 * A command the way yt-dlp reads it, which is how a shell would: quotes keep a text together, `\`
 * takes the next character as it is, and `#` begins a comment.
 */
internal class CommandText(private val text: String) {
    /** Where the quote stands that nothing closes, or null. */
    val openQuote: Int?

    /** Every `\` that a shell would need to go on in the next line. */
    private val continuations: List<Int>

    init {
        var quote: Int? = null
        val lineEnds = mutableListOf<Int>()
        var i = 0
        while (i < text.length) {
            val char = text[i]
            when {
                quote != null ->
                    when (char) {
                        text[quote] -> quote = null
                        // Between single quotes it is a character like any other.
                        '\\' -> if (text[quote] == '"') i++
                    }
                char == '"' || char == '\'' -> quote = i
                char == '#' -> while (i < text.length && text[i] != '\n') i++
                char == '\\' -> {
                    if (i == text.lastIndex || text[i + 1] == '\n') lineEnds += i
                    i++
                }
            }
            i++
        }
        openQuote = quote
        continuations = lineEnds
    }

    fun withoutContinuations(): String = text.filterIndexed { index, _ ->
        continuations.binarySearch(index) < 0
    }
}

/**
 * Makes something that works in a shell work here as well. yt-dlp reads a command from a file,
 * where a line ends without a `\` and where its own name would be one more link.
 */
internal fun String.tidied(): String {
    val options = replace("\r\n", "\n").trim().replaceFirst(ProgramName, "")
    return CommandText(options).withoutContinuations().trim()
}

private val ProgramName = Regex("""^(?:\$\s*)?yt-dlp(?:\.exe)?(?=\s|$)""")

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
