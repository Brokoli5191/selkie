package app.brokoli5191.selkie.cookies

import org.junit.Assert.assertEquals
import org.junit.Test

class LoginPagesTest {
    @Test
    fun `leads to where people sign in`() {
        val pages =
            mapOf(
                "https://www.instagram.com/p/abc/" to "https://www.instagram.com/accounts/login/",
                "https://m.youtube.com/watch?v=1" to "https://www.youtube.com/signin",
                "https://old.reddit.com/r/a/" to "https://www.reddit.com/login/",
                "https://vm.tiktok.com/abc" to "https://www.tiktok.com/login",
            )

        pages.forEach { (link, page) -> assertEquals(page, loginPageOf(link)) }
    }

    @Test
    fun `knows the short names of websites`() {
        assertEquals("https://www.youtube.com/signin", loginPageOf("https://youtu.be/abc?t=3"))
        assertEquals("https://x.com/i/flow/login", loginPageOf("https://twitter.com/a/status/1"))
        assertEquals("https://x.com/i/flow/login", loginPageOf("https://fixupx.com/a/status/1"))
        assertEquals("https://www.pinterest.com/login/", loginPageOf("https://pin.it/abc"))
    }

    @Test
    fun `leads to the front page of all others`() {
        assertEquals("https://example.com/", loginPageOf("http://www.Example.com/watch?v=1"))
        assertEquals("https://video.example.org/", loginPageOf("https://video.example.org"))
    }

    // Everything in front of the name belongs to the website, everything behind it does not.
    @Test
    fun `a similar name is another website`() {
        assertEquals("https://notyoutube.com/", loginPageOf("https://notyoutube.com/a"))
        assertEquals(
            "https://youtube.com.example.net/",
            loginPageOf("https://youtube.com.example.net/"),
        )
    }
}
