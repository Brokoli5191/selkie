package app.brokoli5191.selkie.links

/**
 * All web links in [text] in the order in which they stand there. If several of them lead to the
 * same thing, only the first one counts. The text can be anything: a single link, a list of them,
 * or whole sentences around them.
 */
fun findLinks(text: String): List<String> =
    Link.findAll(text)
        .flatMap { match ->
            val isItalic = text.getOrNull(match.range.first - 1) == '_'
            splitAtNextLink(match.value).map { withoutPunctuation(it, isItalic) }
        }
        .map { if (Scheme.matchesAt(it, 0)) it else "https://$it" }
        .filter(::hasHost)
        .distinctBy(UrlNormalizer::normalize)
        .toList()

private val Scheme = Regex("https?://", RegexOption.IGNORE_CASE)

// What ends a sentence, or a part of one, in Greek, Armenian, Arabic, Urdu, Syriac, N'Ko, Hindi,
// Tibetan, Burmese, Amharic, Khmer and Mongolian. At the end are the signs that are two in one, such
// as ‼, which most people know as emojis.
private const val SENTENCE_ENDS =
    """\u037E\u0589\u060C\u061B\u061F\u06D4\u0700-\u070A\u07F8\u07F9\u0964\u0965""" +
        """\u0F0D-\u0F11\u104A\u104B\u1361-\u1368\u17D4-\u17D6\u1802\u1803\u1808\u1809""" +
        """\u203C\u2047-\u2049"""

// Signs that no link contains, among them emojis and those that Chinese and Japanese texts put
// after one. The numbers stand for signs without a width. Android puts them around a link if it
// stands in a text that is written from right to left.
private const val END =
    """\s\p{Z}\p{Cc}\p{So}\u200B\u200E\u200F\u202A-\u202E\u2060-\u2069\uFEFF""" +
        """<>"“”„«»‹›`\\^{|}→•，。、！？；：（）《》「」『』【】…．｡､$SENTENCE_ENDS"""

// Latin letters with their accents. Chinese or Russian words can stand right in front of a link
// without belonging to it. For Android, `\w` would be the letters of all languages.
private const val WORD = """A-Za-z0-9_\u00C0-\u024F"""

/** A link begins with http, or it looks like `www.example.com` or `example.com/something`. */
private val Link =
    Regex(
        """https?://[^$END]+|(?<![$WORD@./-])""" +
            """(?:www\.[$WORD-]+(?:\.[$WORD-]+)*\.[a-z]{2,}(?:[/?#][^$END]*)?""" +
            """|(?:[$WORD-]+\.)+[a-z]{2,}/[^$END]+)""",
        RegexOption.IGNORE_CASE,
    )

/**
 * Some apps put one link right behind the other, or only a comma between them. A link inside of
 * another one stays there.
 */
private fun splitAtNextLink(links: String): List<String> {
    val starts =
        Scheme.findAll(links)
            .map { it.range.first }
            .filter {
                it == 0 || links[it - 1] !in BeforeInnerLink
            }
    return (listOf(0) + starts + links.length).distinct().zipWithNext { from, to ->
        // An opening bracket at the end belongs to the next link.
        links.substring(from, to).trimEnd('(', '[')
    }
}

/** For example `web.archive.org/web/https://` or `?url=https://`. */
private const val BeforeInnerLink = "/=?&:#+"

/**
 * Takes away what belongs to the sentence around the link.
 *
 * @param isItalic whether it is written _like this_. Other links can end with this sign themselves.
 */
private fun withoutPunctuation(link: String, isItalic: Boolean): String {
    // Brackets belong to the link if they were opened inside of it.
    val unopened =
        Brackets.mapValuesTo(mutableMapOf()) { (closing, opening) ->
            link.count { it == closing } - link.count { it == opening }
        }
    return link.dropLastWhile { last ->
        val count = unopened[last]
        if (count == null) {
            last in Punctuation || last == '_' && isItalic
        } else {
            unopened[last] = count - 1
            count > 0
        }
    }
}

private const val Punctuation = ".,;:!?'*~’‘(["
private val Brackets = mapOf(')' to '(', ']' to '[')

private fun hasHost(link: String): Boolean {
    val host = link.substringAfter("://").takeWhile { it !in "/?#" }.substringAfterLast('@')
    return host.isNotEmpty() && host[0].isLetterOrDigit() || host.startsWith("[")
}
