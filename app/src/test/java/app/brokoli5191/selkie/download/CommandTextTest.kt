package app.brokoli5191.selkie.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandTextTest {
    private fun openQuote(command: String) = CommandText(command).openQuote

    // Everything here has been compared with shlex.split(command, comments=True), which yt-dlp
    // uses.
    @Test
    fun `finds nothing wrong with a command that can be split`() {
        listOf(
                "",
                "-x --audio-format mp3",
                """-o "%(title)s.%(ext)s" --exec 'echo "{}"'""",
                """-o "a 'b" 'c "d'""",
                """-o "a \" b"""",
                """-o "a \\"""",
                """-o 'a\'""",
                """-o it\'s""",
                """-o \"a""",
                "-x # don't",
                "-x a#\"b\n-k",
                "-o \"two\nlines\"",
            )
            .forEach { assertNull(it, openQuote(it)) }
    }

    @Test
    fun `finds the quote that nothing closes`() {
        assertEquals(3, openQuote("""-o "%(title)s.%(ext)s"""))
        assertEquals(3, openQuote("""-o 'a "b" c"""))
        // The first two belong together, so it is the last one.
        assertEquals(13, openQuote("""-o "a -S "ext""""))
        assertEquals(3, openQuote("""-o "a \""""))
        assertEquals(7, openQuote("""-o 'a\''"""))
        assertEquals(12, openQuote("-x # don't\n-'k"))
        assertEquals(3, openQuote("-o \"a # b"))
    }

    @Test
    fun `takes a command from a shell`() {
        assertEquals("-x", "yt-dlp -x".tidied())
        assertEquals("-x", "  \$ yt-dlp -x\n".tidied())
        assertEquals("-x", "yt-dlp.exe\n-x".tidied())
        assertEquals("", "yt-dlp".tidied())
        assertEquals("yt-dlp-plugin", "yt-dlp-plugin".tidied())
    }

    // It would be downloaded every time, besides the shared one.
    @Test
    fun `leaves out the link that a command ends with`() {
        val link = "https://youtu.be/dQw4w9WgXcQ"
        val commands =
            mapOf(
                "yt-dlp $link" to "",
                "yt-dlp -f best $link" to "-f best",
                "-x --audio-format=mp3 \\\n  \"$link\"" to "-x --audio-format=mp3",
                "-f best '$link#t=5' " to "-f best",
                "-f best $link # any video" to "-f best  # any video",
                "--referer $link $link" to "--referer $link",
                "-f best $link $link" to "-f best",
                "-x $link" to "-x",
                "-ci --embed-thumbnail $link" to "-ci --embed-thumbnail",
                "-f best -- $link" to "-f best",
            ) +
                listOf(
                        "--all-subs",
                        "--audio-multistreams",
                        "--geo-bypass",
                        "--no-mtime --quiet",
                        "--playlist-reverse",
                        "--prefer-free-formats",
                        "--xattrs",
                    )
                    .associateBy { "$it $link" }

        for ((command, tidied) in commands) assertEquals(command, tidied, command.tidied())
    }

    @Test
    fun `keeps every link that can belong to an option`() {
        val link = "https://example.com/"
        listOf(
                "--referer $link",
                "--proxy \"$link\"",
                "\"--referer\" $link",
                "-xo $link",
                "--add-headers $link",
                "--geo-verification-proxy $link",
                "--add-headers Referer:$link",
                "--add-headers Referer: $link",
                "--replace-in-metadata title site $link",
                "-f best $link -x",
                "-f best # $link",
                "--exec 'echo $link'",
                "-o \"name $link",
            )
            .forEach { assertEquals(it, it, it.tidied()) }
    }

    @Test
    fun `keeps the lines but not what joins them`() {
        assertEquals("-x \n--audio-format mp3", "-x \\\n--audio-format mp3".tidied())
        assertEquals("-x \n-k", "yt-dlp -x \\\r\n-k \\".tidied())
        // Here it is the last character of a text, and here it stands for itself.
        assertEquals("-o \"a \\\nb\"", "-o \"a \\\nb\"".tidied())
        assertEquals("-o 'a\\'", "-o 'a\\'".tidied())
        assertEquals("-o a\\\\\n-k", "-o a\\\\\n-k".tidied())
        assertEquals("-x # a \\\n-k", "-x # a \\\n-k".tidied())
    }
}
