package app.brokoli5191.selkie.links

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkDetectorTest {
    private fun check(text: String, vararg links: String) =
        assertEquals(links.asList(), findLinks(text))

    @Test
    fun `finds a single link`() {
        check("https://youtu.be/dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ")
        check("  http://example.com \n", "http://example.com")
    }

    @Test
    fun `finds links between words, spaces and lines`() {
        check(
            """
            Look at this: https://vm.tiktok.com/ZMabc/ and
            https://www.instagram.com/p/Cabc_-1/?img_index=2	https://x.com/user/status/1
            """
                .trimIndent(),
            "https://vm.tiktok.com/ZMabc/",
            "https://www.instagram.com/p/Cabc_-1/?img_index=2",
            "https://x.com/user/status/1",
        )
    }

    @Test
    fun `every link comes once`() {
        check(
            "https://example.com/a https://example.com/b https://example.com/a",
            "https://example.com/a",
            "https://example.com/b",
        )
    }

    @Test
    fun `of links to the same thing only the first one counts`() {
        check(
            "https://youtu.be/dQw4w9WgXcQ?si=a https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ?si=a",
        )
        check(
            "https://example.com/a/ http://www.example.com/a https://example.com/a?b",
            "https://example.com/a/",
            "https://example.com/a?b",
        )
    }

    @Test
    fun `finds links with anything in between`() {
        val separators =
            listOf(
                ",",
                ";",
                ", ",
                "|",
                " / ",
                " - ",
                "\n• ",
                "\n2. ",
                "\t",
                "\r\n",
                "\",\"",
                ")(",
            ) +
                // Emojis, arrows, and spaces that are wider or do not end a line.
                listOf("\uD83D\uDE00", "→", "\u00A0", "\u3000", "\u2028") +
                // Nobody can see these.
                listOf("\u200B", "\uFEFF", "\u200E", "\u2069 \u2068", "\u0085")
        for (separator in separators) {
            val text = "https://example.com/a${separator}https://example.com/b"
            check(text, "https://example.com/a", "https://example.com/b")
        }
        check("\u2068https://example.com/a\u2069", "https://example.com/a")
        check("https://example.com/a\u2764\uFE0F", "https://example.com/a")
    }

    @Test
    fun `a line at the end belongs to the link unless there is one in front of it too`() {
        check("https://www.twitch.tv/somebody_", "https://www.twitch.tv/somebody_")
        check("(https://www.instagram.com/reel/Ca_).", "https://www.instagram.com/reel/Ca_")
        check("_https://example.com/a_, she said", "https://example.com/a")
    }

    @Test
    fun `leaves the sentence alone`() {
        check("Watch https://example.com/a.", "https://example.com/a")
        check("Really (https://example.com/a)?!", "https://example.com/a")
        check("„https://example.com/a“, she said", "https://example.com/a")
        check("[text](https://example.com/a)", "https://example.com/a")
        check(
            "<https://example.com/a>; <https://example.com/b>",
            "https://example.com/a",
            "https://example.com/b",
        )
        check("*https://example.com/a*", "https://example.com/a")
        check("https://example.com/a...", "https://example.com/a")
        check("7.89 复制打开抖音 https://v.douyin.com/iRNBho5m/ 复制此链接", "https://v.douyin.com/iRNBho5m/")
        check("看看 http://xhslink.com/abcD，复制本条信息", "http://xhslink.com/abcD")
    }

    // Not everybody puts a space after them, and some languages have none between sentences.
    @Test
    fun `sentences end differently in other languages`() {
        val signs =
            mapOf(
                "Greek" to "\u037E",
                "Armenian" to "\u0589",
                "Arabic" to "\u060C\u061B\u061F",
                "Urdu" to "\u06D4",
                "Syriac" to "\u0700\u0702\u070A",
                "N'Ko" to "\u07F8\u07F9",
                "Hindi" to "\u0964\u0965",
                "Tibetan" to "\u0F0D\u0F0E",
                "Burmese" to "\u104A\u104B",
                "Amharic" to "\u1361\u1362\u1363\u1367\u1368",
                "Khmer" to "\u17D4\u17D5\u17D6",
                "Mongolian" to "\u1802\u1803\u1808\u1809",
                "Chinese and Japanese" to "\u3001\u3002\uFF01\uFF0C\uFF0E\uFF1F\uFF61\uFF64",
                "any" to "\u203C\u2047\u2048\u2049",
            )
        val link = "https://example.com/a"
        for ((language, ends) in signs) {
            for (end in ends) {
                val sign = "$language U+%04X".format(end.code)
                assertEquals(sign, listOf(link), findLinks("$link$end"))
                assertEquals(sign, listOf(link), findLinks("$link${end}x"))
                assertEquals(sign, listOf(link, "$link?b"), findLinks("$link$end$link?b"))
            }
        }
        check("شوف الفيديو ده youtu.be/abc؟", "https://youtu.be/abc")
        check("https://example.com/a،هذا", "https://example.com/a")
        check("https://example.com/a\u203C\uFE0F", "https://example.com/a")
    }

    @Test
    fun `keeps what belongs to a link`() {
        check(
            "https://en.wikipedia.org/wiki/Seal_(disambiguation)",
            "https://en.wikipedia.org/wiki/Seal_(disambiguation)",
        )
        check(
            "https://de.wikipedia.org/wiki/Österreich",
            "https://de.wikipedia.org/wiki/Österreich",
        )
        check(
            "https://example.com/a?b=c,d;e&f=%20!g#h:i",
            "https://example.com/a?b=c,d;e&f=%20!g#h:i",
        )
        check("https://user:secret@example.com:8080/", "https://user:secret@example.com:8080/")
        check("http://[2001:db8::1]:8080/a", "http://[2001:db8::1]:8080/a")
        check("HTTPS://Example.com/A", "HTTPS://Example.com/A")
    }

    @Test
    fun `a link in a link is one link`() {
        check(
            "https://web.archive.org/web/2020/https://example.com/a",
            "https://web.archive.org/web/2020/https://example.com/a",
        )
        check("https://example.com/?u=https://a.com/b", "https://example.com/?u=https://a.com/b")
        check(
            "https://example.com/?q=a+https://a.com/b",
            "https://example.com/?q=a+https://a.com/b",
        )
    }

    @Test
    fun `takes links apart that have nothing in between`() {
        check(
            "https://youtu.be/dQw4w9WgXcQhttps://youtu.be/9bZkp7q19f0",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://youtu.be/9bZkp7q19f0",
        )
    }

    @Test
    fun `understands links without a beginning`() {
        check("www.youtube.com/watch?v=abc", "https://www.youtube.com/watch?v=abc")
        check(
            "youtu.be/abc, youtube.com/shorts/x",
            "https://youtu.be/abc",
            "https://youtube.com/shorts/x",
        )
        check("www.example.com", "https://www.example.com")
        check("Source:youtu.be/abc", "https://youtu.be/abc")
        check("Watch:www.youtube.com/watch?v=abc", "https://www.youtube.com/watch?v=abc")
    }

    // Android would count these as letters of the address. Java does not, so the test cannot fail.
    @Test
    fun `words of another script do not belong to a link without a beginning`() {
        check("看看这个视频youtu.be/dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ")
        check("この動画www.youtube.com/watch?v=abc", "https://www.youtube.com/watch?v=abc")
        check("смотриyoutu.be/dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ")
        check("www.schnäppchen.at", "https://www.schnäppchen.at")
        check("Schau: schnäppchen.at/x", "https://schnäppchen.at/x")
    }

    @Test
    fun `finds nothing where there is no link`() {
        check("")
        check("Hello, how are you?")
        check("https://")
        check("http:// example")
        check("somebody@example.com/abc")
        check("ftp://example.com/a")
        check("1.5/2 and/or z.B./etc file.txt")
        check("example.com")
    }

    @Test
    fun `copes with a very long text`() {
        val links = (1..5000).map { "https://example.com/$it" }
        val text = links.joinToString(" and then ")
        assertEquals(links, findLinks(text + "(".repeat(50_000)))
        assertEquals(links, findLinks(text + ")".repeat(50_000)))
    }
}
