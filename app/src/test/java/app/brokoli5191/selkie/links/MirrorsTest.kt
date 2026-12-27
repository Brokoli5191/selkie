package app.brokoli5191.selkie.links

import org.junit.Assert.assertEquals
import org.junit.Test

class MirrorsTest {
    @Test
    fun `a mirror has the same post as X`() {
        val post = "https://x.com/mira/status/20"
        val links =
            mapOf(
                "https://fxtwitter.com/mira/status/20" to post,
                "http://www.vxtwitter.com/mira/status/20" to post,
                "https://d.fixupx.com/mira/status/20/photo/1" to "$post/photo/1",
                "https://fixvx.com/mira/status/20?s=46&t=a%20b" to "$post?s=46&t=a%20b",
            )

        links.forEach { (link, address) -> assertEquals(address, link.withoutMirror) }
    }

    @Test
    fun `everything else stays as it is`() {
        listOf(
                "https://twitter.com/mira/status/20",
                "https://notfxtwitter.com/mira/status/20",
                "https://example.com/?url=https://fxtwitter.com/mira/status/20",
                "HTTPS://Example.com/a b|c#d",
                "ytsearch:otters",
                "",
            )
            .forEach { assertEquals(it, it.withoutMirror) }
    }
}
