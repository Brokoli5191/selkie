package app.brokoli5191.selkie.ui.log

/**
 * What a program printed, in pieces that are quick to draw.
 *
 * @param lines the way they were printed
 * @param rows the same, only that something very long is cut into several of them
 * @param first the number of the first row. A row keeps its number when others vanish at the
 *   beginning, so that a list can stay where it is.
 */
class LogText private constructor(val lines: List<String>, val rows: List<String>, val first: Int) {
    constructor(lines: List<String> = emptyList()) : this(lines, lines.toRows(), 0)

    /** The same log a little later, or another one. */
    fun changedTo(lines: List<String>): LogText {
        val rows = lines.toRows()
        val gone = this.rows.countGone(rows)
        if (gone == 0 && rows.size == this.rows.size) return this
        return LogText(lines, rows, first + gone)
    }
}

/** How many rows at the beginning are not there any more in [later]. */
private fun List<String>.countGone(later: List<String>): Int =
    indices.firstOrNull { gone ->
        size - gone <= later.size && (gone..lastIndex).all { this[it] == later[it - gone] }
    } ?: size

/** Some commands print everything about a video in a single line, which could take seconds. */
private fun List<String>.toRows(): List<String> =
    if (none { it.length > MAX_ROW }) this
    else flatMap { if (it.length > MAX_ROW) it.chunked(MAX_ROW) else listOf(it) }

/**
 * All lines as one text. If there are more than [max] characters, the middle is missing: the
 * beginning says what was started, and the end why it failed.
 */
fun List<String>.toText(max: Int): String {
    val text = joinToString("\n")
    if (text.length <= max) return text
    return text.take(max / 2) + "\n…\n" + text.takeLast(max / 2)
}

enum class LogKind {
    Error,
    Warning,
    Other,
}

fun kindOf(line: String): LogKind =
    when {
        ERROR.matchesAt(line, 0) -> LogKind.Error
        WARNING.matchesAt(line, 0) -> LogKind.Warning
        else -> LogKind.Other
    }

/**
 * Of yt-dlp, about options that it does not know, of gallery-dl, and from Python if one of them
 * fails itself.
 */
private val ERROR =
    Regex("""ERROR:|[\w.-]+: error: |\[[^\]]+\]\[error\] |[\w.]*(?:Error|Exception)(?:: .*)?$""")

private val WARNING = Regex("""WARNING:|\[[^\]]+\]\[warning\] """)

private const val MAX_ROW = 2_000
