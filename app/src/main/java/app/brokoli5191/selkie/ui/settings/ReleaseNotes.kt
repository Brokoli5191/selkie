package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

/**
 * What a release is about. The text of a release on GitHub goes on with things about its files,
 * which are of no use to somebody who updates in the app.
 */
fun releaseNotes(release: String): String =
    release.lineSequence().takeWhile { it.trim() != "---" }.joinToString("\n").trim()

/** How the parts of a text look that was written in Markdown. */
data class MarkdownStyle(
    val heading: SpanStyle = SpanStyle(fontWeight = FontWeight.SemiBold),
    val link: SpanStyle = SpanStyle(),
)

/**
 * Turns Markdown into text with headings, lists, bold, italic, code and links. Only links to the
 * web can be tapped. Nothing is loaded, and what this does not know is shown as plain text.
 */
fun markdownText(
    markdown: String,
    style: MarkdownStyle = MarkdownStyle(),
    onLink: (url: String) -> Unit = {},
): AnnotatedString = buildAnnotatedString {
    val inline = InlineMarkdown(this, style, onLink)
    var last: Block? = null
    for (block in blocksOf(markdown.take(MAX_LENGTH))) {
        last?.let { gap(if (belongsTogether(it, block)) 0.4.em else 1.em) }
        when (block) {
            is Block.Heading ->
                withStyle(ParagraphStyle()) {
                    withStyle(style.heading) { inline.write(block.text) }
                }
            is Block.Item ->
                withStyle(ParagraphStyle(textIndent = block.indent())) {
                    append("${block.mark}\u00A0\u00A0")
                    inline.write(block.text)
                }
            is Block.Paragraph -> withStyle(ParagraphStyle()) { inline.write(block.text) }
            is Block.Code -> withStyle(ParagraphStyle()) { withStyle(CODE) { append(block.text) } }
        }
        last = block
    }
}

/** An empty line that is lower than the others. A line is never lower than its letters. */
private fun AnnotatedString.Builder.gap(height: TextUnit) {
    withStyle(ParagraphStyle(lineHeight = height, lineHeightStyle = EXACT)) {
        withStyle(SpanStyle(fontSize = height / 2)) { append(' ') }
    }
}

private val EXACT = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun belongsTogether(before: Block, after: Block): Boolean =
    after is Block.Item && (before is Block.Item || before is Block.Heading)

private sealed interface Block {
    data class Heading(val text: String) : Block

    /** @param mark a dot, or the number if the list has some */
    data class Item(val level: Int, val mark: String, val text: String) : Block

    data class Paragraph(val text: String) : Block

    data class Code(val text: String) : Block
}

/** The lines of an item begin below its first word, and not below its mark. */
private fun Block.Item.indent(): TextIndent {
    val start = level * 1.2
    return TextIndent(firstLine = start.em, restLine = (start + 0.5 + 0.35 * mark.length).em)
}

private fun blocksOf(markdown: String): List<Block> {
    val blocks = mutableListOf<Block>()
    var canGoOn = false
    var code: MutableList<String>? = null
    for (line in markdown.replace(COMMENT, "").lines()) {
        val content = line.trim()
        val codeLines = code
        if (content.startsWith("```")) {
            if (codeLines != null) blocks += Block.Code(codeLines.joinToString("\n"))
            code = if (codeLines == null) mutableListOf() else null
            canGoOn = false
        } else if (codeLines != null) {
            codeLines += line
        } else if (content.isEmpty()) {
            canGoOn = false
        } else {
            val new = headingOf(content) ?: itemOf(line)
            val before = blocks.lastOrNull()
            when {
                new != null -> blocks += new
                // Long lines are broken in the source, which means nothing.
                canGoOn && before is Block.Item ->
                    blocks[blocks.lastIndex] = before.copy(text = "${before.text} $content")
                canGoOn && before is Block.Paragraph ->
                    blocks[blocks.lastIndex] = Block.Paragraph("${before.text} $content")
                else -> blocks += Block.Paragraph(content)
            }
            canGoOn = new !is Block.Heading
        }
    }
    code?.let { blocks += Block.Code(it.joinToString("\n")) }
    return blocks
}

private fun headingOf(line: String): Block.Heading? =
    HEADING.matchEntire(line)?.let { Block.Heading(it.groupValues[1]) }

private fun itemOf(line: String): Block.Item? {
    val (space, mark, text) = ITEM.matchEntire(line)?.destructured ?: return null
    return Block.Item(
        level = (space.replace("\t", "  ").length / 2).coerceAtMost(3),
        mark = if (mark.length == 1) "•" else mark,
        text = text,
    )
}

/** Writes what stands within a line. */
private class InlineMarkdown(
    private val output: AnnotatedString.Builder,
    private val style: MarkdownStyle,
    private val onLink: (url: String) -> Unit,
) {
    fun write(text: String) = write(text, depth = 0, isLink = false)

    /** @param isLink whether this is the text of a link, which cannot have another one in it */
    private fun write(text: String, depth: Int, isLink: Boolean) {
        if (depth > MAX_DEPTH) {
            output.append(text)
            return
        }
        var position = 0
        for (match in SPECIAL.findAll(text)) {
            output.append(text, position, match.range.first)
            position = match.range.last + 1
            val (escaped, code, picture, label, url, _, bold, italic, address, entity) =
                match.destructured
            when {
                label.isNotEmpty() ->
                    link(url, isLink) { write(label, depth + 1, isLink = isLink || it) }
                address.isNotEmpty() -> link(address, isLink) { output.append(address) }
                code.isNotEmpty() -> output.withStyle(CODE) { append(code.trim()) }
                bold.isNotEmpty() -> output.withStyle(BOLD) { write(bold, depth + 1, isLink) }
                italic.isNotEmpty() -> output.withStyle(ITALIC) { write(italic, depth + 1, isLink) }
                // Of a tag of HTML nothing is left.
                else -> output.append(escaped + picture + ENTITIES[entity].orEmpty())
            }
        }
        output.append(text, position, text.length)
    }

    /** @param content is told whether it stands in a link now */
    private fun link(url: String, isLink: Boolean, content: (Boolean) -> Unit) {
        if (isLink || !WEB.matches(url)) {
            content(false)
        } else {
            val link = LinkAnnotation.Url(url, TextLinkStyles(style.link)) { onLink(url) }
            output.withLink(link) { content(true) }
        }
    }
}

private val COMMENT = Regex("""(?s)<!--.*?(?:-->|\z)""")
private val HEADING = Regex("""#{1,6}\s+(.*?)\s*#*""")
private val ITEM = Regex("""(\s*)([-*+]|\d{1,3}[.)])\s+(.+?)\s*""")
private val WEB = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

// Groups have no names here, because Android 7 cannot ask for them.
private val SPECIAL =
    listOf(
            // A character that means nothing special
            """\\([\\`*_{}\[\]()#+.!<>~|\-])""",
            // Code
            """(?<!`)`+([^`]+)`+""",
            // A picture, of which only the description is left
            """!\[([^\[\]]*)]\([^()]*\)""",
            // A link, whose address can have parentheses in it
            """\[([^\[\]]+)]\(<?([^\s()<>]*(?:\([^\s()<>]*\)[^\s()<>]*){0,9})>?(?:\s[^)]*)?\)""",
            // Bold
            """(\*\*|__)(?=\S)(.{1,500}?)(?<=\S)\6""",
            // Italic. The underscore also stands in names, so it does not count.
            """(?<![\w*])\*(?=[^\s*])([^*]+)(?<=\S)\*(?![\w*])""",
            // An address by itself, without the full stop after it
            """<?(https?://[^\s<>"]*[^\s<>".,:;!?'()\[\]*_])>?""",
            """&(amp|lt|gt|quot|nbsp);""",
            // HTML
            """</?[a-zA-Z][^<>]*>""",
        )
        .joinToString("|")
        .toRegex()

private val ENTITIES =
    mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "nbsp" to "\u00A0")

private val CODE = SpanStyle(fontFamily = FontFamily.Monospace)
private val BOLD = SpanStyle(fontWeight = FontWeight.Bold)
private val ITALIC = SpanStyle(fontStyle = FontStyle.Italic)

/** Far more than anybody would read. */
private const val MAX_LENGTH = 10_000
private const val MAX_DEPTH = 4
