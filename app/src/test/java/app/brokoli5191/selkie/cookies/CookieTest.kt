package app.brokoli5191.selkie.cookies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The expectations were checked with the YoutubeDLCookieJar of yt-dlp 2026.12.12. */
class CookieTest {
    private fun entriesOf(vararg cookies: Cookie): List<String> =
        cookies.asList().toNetscapeFile().lines().filterNot { it.startsWith("#") || it.isEmpty() }

    @Test
    fun `the file starts with the line that Python looks for`() =
        assertEquals("# Netscape HTTP Cookie File", emptyList<Cookie>().toNetscapeFile().lines()[0])

    @Test
    fun `a cookie for all subdomains says so twice`() =
        assertEquals(
            listOf(".example.com\tTRUE\t/\tTRUE\t4102444800\tid\tabc"),
            entriesOf(Cookie(".example.com", "id", "abc", expiresAt = 4_102_444_800)),
        )

    // http.cookiejar stops with an AssertionError if the dot and the second column do not agree.
    @Test
    fun `a cookie for one host says so twice`() =
        assertEquals(
            listOf("example.com\tFALSE\t/login\tFALSE\t4102444800\tid\tabc"),
            entriesOf(
                Cookie(
                    host = "example.com",
                    name = "id",
                    value = "abc",
                    path = "/login",
                    isSecure = false,
                    expiresAt = 4_102_444_800,
                ),
            ),
        )

    // Python alone would take 0 for expired, but yt-dlp reads the cookie first and then corrects
    // it.
    @Test
    fun `a cookie without an expiry has a zero`() =
        assertEquals(
            listOf(".example.com\tTRUE\t/\tTRUE\t0\tid\tabc"),
            entriesOf(Cookie(".example.com", "id", "abc")),
        )

    @Test
    fun `strange values stay as they are`() {
        for (value in listOf("", "a b ", "\"quoted\"", "a=b; c", "#x", "žluťoučký")) {
            val entry = entriesOf(Cookie(".example.com", "id", value)).single()

            assertEquals(value, entry.split("\t").last())
            assertEquals(7, entry.split("\t").size)
        }
    }

    // Browsers accept a tab in a cookie. yt-dlp skips such a line, but it also prints it completely
    // as a warning, and that ends up in the log of the task.
    @Test
    fun `a value with a tab never makes a line that yt-dlp complains about`() {
        val good = Cookie(".example.com", "id", "abc")
        val bad = Cookie(".example.com", "token", "secret\tvalue")

        val entries = entriesOf(good, bad)

        assertTrue("$entries", entries.all { it.split("\t").size == 7 })
    }

    @Test
    fun `the value does not appear in a text for people`() {
        val cookie = Cookie(".example.com", "id", "secret")

        assertFalse("secret" in "$cookie ${listOf(cookie)} ${runCatching { error("$cookie") }}")
    }
}
