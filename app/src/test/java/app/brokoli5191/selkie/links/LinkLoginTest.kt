package app.brokoli5191.selkie.links

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkLoginTest {
    @Test
    fun `leaves out a name and a password`() {
        assertEquals(
            "https://example.com/video?id=1",
            "https://otter:secret@example.com/video?id=1".withoutLogin(),
        )
        assertEquals("socks5://example.com:1080", "socks5://otter@example.com:1080".withoutLogin())
        // Not every program writes them as an address needs them.
        assertEquals(
            "http://example.com:80",
            "http://otter:p@ss word@example.com:80".withoutLogin(),
        )
    }

    @Test
    fun `leaves out those of every link`() {
        assertEquals(
            "https://example.com/a\nhttps://example.com/b",
            "https://otter:secret@example.com/a\nhttps://seal:secret@example.com/b".withoutLogin(),
        )
    }

    @Test
    fun `leaves everything else as it is`() {
        for (link in
            listOf(
                "https://www.tiktok.com/@otters/video/1",
                "https://example.com/?mail=otter@example.com",
                "https://example.com#otter@example.com",
                "https://example.com?mail=otter@example.com",
                "https://example.com\notter@example.com",
                "https://example.com/play?src=https://example.org&by=otter@example.com",
                "",
            )) assertEquals(link, link.withoutLogin())
    }
}
