package app.brokoli5191.selkie.crash

import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IssueAddressTest {
    private val versions =
        """
        Selkie 1.0.0 (1000000)
        yt-dlp 2026.12.12
        Android 17 (API 37), arm64-v8a
        samsung SM-S928B
        """
            .trimIndent()

    private fun fields(trace: String): Map<String, String> =
        fieldsOf(issueAddress("$versions\n\n$trace"))

    private fun fieldsOf(address: String): Map<String, String> =
        address.substringAfter('?').split('&').associate { field ->
            field.substringBefore('=') to URLDecoder.decode(field.substringAfter('='), "UTF-8")
        }

    private fun calls(name: String, count: Int) =
        List(count) { "\tat app.$name.call$it(File.kt:$it)" }

    @Test
    fun `fills in everything that is known`() {
        val trace = "java.io.IOException: 100% & more?\n\tat app.File.write(File.kt:7)\n"

        val fields = fields(trace)

        assertEquals("Crash: IOException: 100% & more?", fields["title"])
        assertEquals(trace, fields["log"])
        // This field has only one line.
        assertEquals(
            "Selkie 1.0.0 (1000000), yt-dlp 2026.12.12, Android 17 (API 37), arm64-v8a, " +
                "samsung SM-S928B",
            fields["version"],
        )
    }

    @Test
    fun `an error without a message has a title as well`() {
        assertEquals(
            "Crash: NullPointerException",
            fields("java.lang.NullPointerException\n\tat a.B.c(B.kt:1)")["title"],
        )
    }

    /** GitHub ignores what it does not know, so nobody would notice a field with a new name. */
    @Test
    fun `the form has all the fields`() {
        val address = issueAddress("$versions\n\njava.lang.Error")
        val fields = fieldsOf(address)
        val form = File("../.github/ISSUE_TEMPLATE", fields.getValue("template")).readLines()
        val ids = form.map(String::trim).filter { it.startsWith("id: ") }.map { it.drop(4) }

        assertTrue(address.startsWith("https://github.com/Brokoli5191/selkie/issues/new?"))
        assertEquals(emptySet<String>(), fields.keys - ids.toSet() - "template" - "title")
    }

    @Test
    fun `a long trace keeps every error and the calls right below it`() {
        val trace =
            (listOf("java.lang.RuntimeException: outside") +
                    calls("Outer", 300) +
                    "Caused by: java.io.IOException: inside" +
                    calls("Inner", 300) +
                    "\t... 12 more")
                .joinToString("\n")

        val log = fields(trace).getValue("log").lines()

        assertEquals("java.lang.RuntimeException: outside", log.first())
        assertEquals("\tat app.Outer.call0(File.kt:0)", log[1])
        val cause = log.indexOf("Caused by: java.io.IOException: inside")
        assertEquals("\t…", log[cause - 1])
        assertEquals("\tat app.Inner.call0(File.kt:0)", log[cause + 1])
        assertEquals("\t... 12 more", log.last())
        assertTrue("Only ${log.size} lines", log.size > 40)
    }

    @Test
    fun `fits into an address whatever has happened`() {
        val reports =
            listOf(
                "java.lang.StackOverflowError\n" + calls("Loop", 1024).joinToString("\n"),
                "java.lang.IllegalStateException: " + "ü😀".repeat(30_000),
                List(500) { "Caused by: java.lang.Error: $it" }.joinToString("\n"),
                "",
            )

        for (trace in reports) {
            val address = issueAddress("$versions\n\n$trace")

            // Whoever has to sign in first gets it inside of another address.
            assertTrue(URLEncoder.encode(address, "UTF-8").length <= 7_500)
            assertFalse(address.any { it.isWhitespace() || it.code > 127 })
            assertEquals(trace.take(20), fieldsOf(address).getValue("log").take(20))
        }
    }
}
