package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {
    private fun markdown(text: String) = markdownText(text.trimIndent())

    /** The lines without those that are only there for the space between them. */
    private fun lines(text: String): List<String> =
        markdown(text)
            .run { paragraphStyles.map { this.text.substring(it.start, it.end) } }
            .filter(String::isNotBlank)

    /** What stands in a style, and in which one. */
    private fun AnnotatedString.styled(fits: (SpanStyle) -> Boolean): List<String> =
        spanStyles.filter { fits(it.item) }.map { text.substring(it.start, it.end) }

    private fun AnnotatedString.links(): Map<String, String> =
        getLinkAnnotations(0, length).associate {
            text.substring(it.start, it.end) to (it.item as LinkAnnotation.Url).url
        }

    @Test
    fun `only the beginning of a release is about what is new`() {
        assertEquals(
            "### New\n- Folders",
            releaseNotes("### New\r\n- Folders\r\n\r\n--- \r\n### Files\r\n- arm64"),
        )
        assertEquals("A -- b\n----", releaseNotes("A -- b\n----"))
        assertEquals("", releaseNotes("---\nFiles"))
    }

    @Test
    fun `headings, paragraphs and lists get lines of their own`() =
        assertEquals(
            listOf(
                "New",
                "A paragraph that goes on in the next line",
                "•\u00A0\u00A0First thing",
                "•\u00A0\u00A0Second thing that also goes on",
                "•\u00A0\u00A0Deeper",
                "1.\u00A0\u00A0Counted",
                "Another paragraph",
            ),
            lines(
                """
                ## New ##
                A paragraph that goes on
                in the next line

                - First thing
                * Second thing
                  that also goes on
                    + Deeper
                1. Counted

                Another paragraph
                """,
            ),
        )

    @Test
    fun `bold, italic and code look like that`() {
        val text = markdown("**Bold with `code`** and *italic* and __bold *both*__, `2 * 3 * 4`")

        assertEquals("Bold with code and italic and bold both, 2 * 3 * 4", text.text)
        assertEquals(
            listOf("Bold with code", "bold both"),
            text.styled { it.fontWeight == FontWeight.Bold },
        )
        assertEquals(
            listOf("italic", "both"),
            text.styled { it.fontStyle == FontStyle.Italic },
        )
        assertEquals(
            listOf("code", "2 * 3 * 4"),
            text.styled { it.fontFamily == FontFamily.Monospace },
        )
    }

    @Test
    fun `what only looks like Markdown stays as it is`() {
        for (text in
            listOf(
                "2 * 3 * 4",
                "snake_case_name",
                "[not a link] (at all)",
                "** not bold **",
                "#12 is not a heading",
                "-5 degrees",
                "a < b > c",
                "AT&T",
            )) {
            val shown = markdown(text)
            assertEquals(text, shown.text)
            assertTrue(text, shown.spanStyles.isEmpty())
        }
        assertEquals("*not italic*", markdown("""\*not italic\*""").text)
    }

    @Test
    fun `links lead to the web`() {
        val opened = mutableListOf<String>()
        val text =
            markdownText(
                "[**Issue** 12](https://example.com/a_(b)?c=d \"Title\"), <https://example.com/x>. " +
                    "See https://example.com/y.",
                onLink = opened::add,
            )

        assertEquals("Issue 12, https://example.com/x. See https://example.com/y.", text.text)
        assertEquals(
            mapOf(
                "Issue 12" to "https://example.com/a_(b)?c=d",
                "https://example.com/x" to "https://example.com/x",
                "https://example.com/y" to "https://example.com/y",
            ),
            text.links(),
        )
        text.getLinkAnnotations(0, 1).single().item.let {
            it.linkInteractionListener!!.onClick(it)
        }
        assertEquals(listOf("https://example.com/a_(b)?c=d"), opened)
    }

    @Test
    fun `other addresses cannot be tapped`() {
        for (address in listOf("javascript:alert(1)", "intent://a#Intent;end", "file:///a", "#a")) {
            val text = markdown("[Tap here]($address)")

            assertEquals("Tap here", text.text)
            assertTrue(address, text.links().isEmpty())
        }
    }

    @Test
    fun `there is no link in a link`() {
        val text = markdown("[See https://example.com/a](https://example.com/b)")

        assertEquals(mapOf("See https://example.com/a" to "https://example.com/b"), text.links())
    }

    @Test
    fun `pictures, HTML and comments are left out`() =
        assertEquals(
            listOf("An otter Text & more"),
            lines(
                "<!-- hidden\n## Heading --> ![An otter](https://example.com/a.png) <b>Text</b> &amp; more",
            ),
        )

    @Test
    fun `code in several lines is not touched`() =
        assertEquals(
            listOf("a **b**\n  - c", "After it"),
            lines("```kotlin\na **b**\n  - c\n```\nAfter it"),
        )

    @Test
    fun `survives texts that nobody would write`() {
        val nasty =
            listOf(
                    "**a ",
                    "__a ",
                    "[",
                    "![",
                    "[a](",
                    "`",
                    "(",
                    "<a",
                    "*",
                    "# ",
                    "- ",
                    "\\",
                    "&",
                    "> ",
                )
                .map { it.repeat(20_000 / it.length) } + "[a](" + "()".repeat(9_000) + ")"

        for (text in nasty) markdownText(text)

        assertEquals("", markdownText("").text)
        assertTrue(markdownText("a".repeat(1_000_000)).length <= 10_000)
    }
}
