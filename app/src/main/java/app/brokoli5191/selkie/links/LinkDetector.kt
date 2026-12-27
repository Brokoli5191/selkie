package app.brokoli5191.selkie.links

/**
 * All web links in [text], each of them once and in the order in which they stand there. The text
 * can be anything: a single link, a list of them, or whole sentences around them.
 */
fun findLinks(text: String): List<String> =
    Link.findAll(text)
        .flatMap { splitAtNextLink(it.value) }
        .map(::withoutPunctuation)
        .map { if (Scheme.matchesAt(it, 0)) it else "https://$it" }
        .filter(::hasHost)
        .distinct()
        .toList()

private val Scheme = Regex("https?://", RegexOption.IGNORE_CASE)

// Signs that no link contains, among them those that Chinese and Japanese texts put after one.
private const val END = """\s<>"“”„«»‹›`\\^{|}，。、！？；：（）《》「」『』【】…"""

/** A link begins with http, or it looks like `www.example.com` or `example.com/something`. */
private val Link =
    Regex(
        """https?://[^$END]+|(?<![\w@.:/-])(?:www\.[\w-]+(?:\.[\w-]+)*\.[a-z]{2,}(?:[/?#][^$END]*)?""" +
            """|(?:[\w-]+\.)+[a-z]{2,}/[^$END]+)""",
        RegexOption.IGNORE_CASE,
    )

/** Some apps put one link right behind the other. A link inside of another one stays there. */
private fun splitAtNextLink(links: String): List<String> {
    val starts =
        Scheme.findAll(links)
            .map { it.range.first }
            .filter {
                it == 0 || links[it - 1].isLetterOrDigit()
            }
    return (listOf(0) + starts + links.length).distinct().zipWithNext { from, to ->
        links.substring(from, to)
    }
}

/** Takes away what belongs to the sentence around the link. */
private fun withoutPunctuation(link: String): String {
    // Brackets belong to the link if they were opened inside of it.
    val unopened =
        Brackets.mapValuesTo(mutableMapOf()) { (closing, opening) ->
            link.count { it == closing } - link.count { it == opening }
        }
    return link.dropLastWhile { last ->
        val count = unopened[last]
        if (count == null) {
            last in Punctuation
        } else {
            unopened[last] = count - 1
            count > 0
        }
    }
}

private const val Punctuation = ".,;:!?'*_~’‘(["
private val Brackets = mapOf(')' to '(', ']' to '[')

private fun hasHost(link: String): Boolean {
    val host = link.substringAfter("://").takeWhile { it !in "/?#" }.substringAfterLast('@')
    return host.isNotEmpty() && host[0].isLetterOrDigit() || host.startsWith("[")
}
