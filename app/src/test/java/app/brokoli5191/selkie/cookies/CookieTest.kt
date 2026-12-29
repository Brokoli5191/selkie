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
    fun `a website would send all attributes again`() {
        val session =
            Cookie(
                host = ".example.com",
                name = "id",
                value = "a=b%3B c",
                path = "/login",
                expiresAt = 4_102_444_800,
                isHttpOnly = true,
                sameSite = Cookie.SameSite.None,
                priority = Cookie.Priority.High,
                isPartitioned = true,
            )

        assertEquals(
            "https://example.com" to
                "id=a=b%3B c; Path=/login; Domain=example.com; " +
                    "Expires=Fri, 01 Jan 2100 00:00:00 GMT; Secure; HttpOnly; SameSite=None; " +
                    "Priority=High; Partitioned",
            session.origin(),
        )
    }

    // With the domain, the cookie would go to the subdomains as well.
    @Test
    fun `a website would not send what a cookie does not have`() =
        assertEquals(
            "https://www.example.com" to "theme=; Path=/; Priority=Medium",
            Cookie("www.example.com", "theme", "", isSecure = false).origin(),
        )

    // The browser remembers it and does not take a secure cookie from such a page.
    @Test
    fun `a cookie comes from the same kind of page as before`() {
        val plain = Cookie("example.com", "a", "1", isSecure = false, isFromHttp = true)

        assertEquals("http://example.com", plain.origin().first)
        assertEquals("https://example.com", plain.copy(isSecure = true).origin().first)
    }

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

    // Chromium only replaces a cookie if the host, the name and the path are the same.
    @Test
    fun `a cookie is deleted where it was set`() {
        val everywhere = Cookie(".example.com", "id", "secret", path = "/login").deletions()
        val onOneHost = Cookie("www.example.com", "id", "secret").deletions()

        assertEquals(setOf("https://example.com"), everywhere.map { it.first }.toSet())
        assertTrue(everywhere.all { "id=removed; Path=/login; Domain=example.com;" in it.second })
        assertEquals(setOf("https://www.example.com"), onOneHost.map { it.first }.toSet())
        assertTrue(onOneHost.none { "Domain" in it.second })
    }

    @Test
    fun `a cookie without encryption is deleted at both addresses`() =
        assertEquals(
            listOf("https://example.com", "http://example.com"),
            Cookie("example.com", "id", "abc", isSecure = false).deletions().map { it.first },
        )

    @Test
    fun `what deletes a cookie has expired and does not contain it`() {
        for (isSecure in listOf(true, false)) {
            val deletions = Cookie("example.com", "id", "secret", isSecure = isSecure).deletions()

            assertTrue(deletions.all { "Expires=Thu, 01 Jan 1970 00:00:00 GMT" in it.second })
            assertTrue(deletions.none { "secret" in it.second })
            assertTrue(deletions.all { ("Secure" in it.second) == isSecure })
        }
    }

    @Test
    fun `what was written can be read again`() {
        val cookies =
            listOf(
                Cookie(".example.com", "id", "a=b%3B c", expiresAt = 4_102_444_800),
                Cookie("www.example.com", "theme", "", path = "/a", isSecure = false),
            )

        assertEquals(cookies, cookiesIn(cookies.toNetscapeFile()))
    }

    // From the extension "Get cookies.txt LOCALLY", from curl, and from one that writes the numbers
    // of Python.
    @Test
    fun `reads what others have written`() =
        assertEquals(
            listOf(
                Cookie(".example.com", "id", "abc", expiresAt = 4_102_444_800),
                Cookie(".example.com", "session", "def", isHttpOnly = true),
                Cookie(".example.com", "theme", "dark", expiresAt = 4_102_444_800),
            ),
            cookiesIn(
                """
                # Netscape HTTP Cookie File
                # https://curl.haxx.se/rfc/cookie_spec.html

                .example.com	TRUE	/	TRUE	4102444800	id	abc
                #HttpOnly_.example.com	TRUE	/	TRUE	-1	session	def
                example.com	true	/	true	4102444800.5	theme	dark
                """
                    .trimIndent(),
            ),
        )

    @Test
    fun `leaves out what is not a cookie`() =
        assertEquals(
            emptyList<Cookie>(),
            cookiesIn(
                """
                <!DOCTYPE html>
                #.example.com	TRUE	/	TRUE	4102444800	id	abc
                .example.com	TRUE	/	TRUE	4102444800	id
                .example.com	TRUE	/	TRUE	4102444800		abc
                	TRUE	/	TRUE	4102444800	id	abc
                name	host	path	secure	expires	value	size
                """
                    .trimIndent(),
            ),
        )

    @Test
    fun `a cookie without an end is always valid`() {
        val now = 1_800_000_000_000
        assertTrue(Cookie("example.com", "id", "abc").isValid(now))
        assertTrue(Cookie("example.com", "id", "abc", expiresAt = 1_800_000_001).isValid(now))
        assertFalse(Cookie("example.com", "id", "abc", expiresAt = 1_800_000_000).isValid(now))
    }
}
