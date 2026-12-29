package app.brokoli5191.selkie.download

/**
 * A command the way yt-dlp reads it, which is how a shell would: quotes keep a text together, `\`
 * takes the next character as it is, and `#` begins a comment.
 */
internal class CommandText(private val text: String) {
    /** Where the quote stands that nothing closes, or null. */
    val openQuote: Int?

    /** Whether whatever comes next would only be a part of a comment. */
    val endsInComment: Boolean

    /** Every `\` that a shell would need to go on in the next line. */
    private val continuations: List<Int>

    /** Where what yt-dlp takes one by one stands. */
    private val words: List<IntRange>

    init {
        var quote: Int? = null
        val lineEnds = mutableListOf<Int>()
        val found = mutableListOf<IntRange>()
        var wordStart: Int? = null
        var isInComment = false
        var i = 0
        while (i < text.length) {
            val char = text[i]
            if (quote == null) {
                if (char !in BETWEEN_WORDS) {
                    wordStart = wordStart ?: i
                } else {
                    wordStart?.let { found += it until i }
                    wordStart = null
                }
            }
            when {
                quote != null ->
                    when (char) {
                        text[quote] -> quote = null
                        // Between single quotes it is a character like any other.
                        '\\' -> if (text[quote] == '"') i++
                    }
                char == '"' || char == '\'' -> quote = i
                char == '#' -> {
                    while (i < text.length && text[i] != '\n') i++
                    isInComment = i == text.length
                }
                char == '\\' -> {
                    if (i == text.lastIndex || text[i + 1] == '\n') lineEnds += i
                    i++
                }
            }
            i++
        }
        wordStart?.let { found += it until text.length }
        openQuote = quote
        endsInComment = isInComment
        continuations = lineEnds
        words = found
    }

    fun withoutContinuations(): String = text.filterIndexed { index, _ ->
        continuations.binarySearch(index) < 0
    }

    /** Without the links at the end that are certainly no value of an option. */
    fun withoutLinksAtTheEnd(): String {
        if (openQuote != null) return text
        var result = text
        for (index in words.indices.reversed()) {
            if (!isLinkOfItsOwn(index) && wordAt(index) != ONLY_LINKS) break
            val word = words[index]
            var end = word.last + 1
            // What follows a `#` in a link is a comment for yt-dlp.
            if (text.getOrNull(end) == '#') {
                while (end < text.length && text[end] != '\n') end++
            }
            result = result.removeRange(word.first, end)
        }
        return result
    }

    private fun isLinkOfItsOwn(index: Int): Boolean {
        if (!Link.containsMatchIn(wordAt(index))) return false
        if ((2..3).any { wordAt(index - it) in WithSeveralValues }) return false
        val before = wordAt(index - 1)
        val canHaveValue = before.startsWith('-') && !WithoutValue.matches(before)
        // A header that somebody has forgotten to put into quotes, as in `Referer: https://…`
        return !canHaveValue && !before.endsWith(':')
    }

    /** As yt-dlp gets it, more or less. Empty if there is none. */
    private fun wordAt(index: Int): String =
        words.getOrNull(index)?.let { text.substring(it).filterNot(QUOTING::contains) }.orEmpty()

    companion object {
        private const val BETWEEN_WORDS = " \t\r\n#"
        private const val QUOTING = "\"'\\"
        private val Link = Regex("""^https?://""", RegexOption.IGNORE_CASE)

        /**
         * Whatever follows it is a link. At the end of a command, that would be Selkie's options.
         */
        private const val ONLY_LINKS = "--"

        /**
         * Options of yt-dlp that take no value or have theirs already. A few rare ones are missing.
         */
        val WithoutValue =
            Regex(
                "--|--.*=.*|-[46FUceghijknqsvwxCJ]+|--xattrs?|--(audio|video)-multistreams|" +
                    "--(add-chapters|add-metadata|continue|extract-audio|flat-playlist)|" +
                    "--(geo-bypass|mark-watched|mtime|netrc|newline|part|progress|quiet)|" +
                    "--(simulate|skip-download|verbose|windows-filenames)|" +
                    "--(playlist-(random|reverse)|break-(on-.*|per-input))|" +
                    "--(no|yes|embed|write|keep|list|force|ignore|split|restrict|live)-.*|" +
                    "--(abort|all|allow|check|dump|get|hls|prefer|youtube)-.*",
            )

        /** The options of yt-dlp that take more than one value. */
        private val WithSeveralValues = setOf("--replace-in-metadata", "--print-to-file", "--alias")
    }
}

/**
 * Makes something that works in a shell work here as well. yt-dlp reads a command from a file,
 * where a line ends without a `\` and where its own name would be one more link. So would the link
 * that a command from a guide ends with, which would be downloaded every time.
 */
internal fun String.tidied(): String {
    val options = replace("\r\n", "\n").trim().replaceFirst(ProgramName, "")
    val joined = CommandText(options).withoutContinuations()
    return CommandText(joined).withoutLinksAtTheEnd().trim()
}

private val ProgramName = Regex("""^(?:\$\s*)?yt-dlp(?:\.exe)?(?=\s|$)""")
