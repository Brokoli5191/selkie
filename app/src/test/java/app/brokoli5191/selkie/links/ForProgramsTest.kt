package app.brokoli5191.selkie.links

import org.junit.Assert.assertEquals
import org.junit.Test

class ForProgramsTest {
    @Test
    fun `everything is in ASCII`() {
        val links =
            mapOf(
                "https://www.bilibili.com/video/BV1J8hQzkE6k?t=汉字" to
                    "https://www.bilibili.com/video/BV1J8hQzkE6k?t=%E6%B1%89%E5%AD%97",
                "https://example.com/Käse/🦭#ü" to
                    "https://example.com/K%C3%A4se/%F0%9F%A6%AD#%C3%BC",
                "https://müller.example:8080/a" to "https://xn--mller-kva.example:8080/a",
                "https://jürgen:pä@example.com" to "https://j%C3%BCrgen:p%C3%A4@example.com",
                "http://vxtwitter.com/mira/status/20?s=ä" to
                    "https://x.com/mira/status/20?s=%C3%A4",
            )

        links.forEach { (link, address) -> assertEquals(address, link.forPrograms) }
    }

    @Test
    fun `what is escaped already is not escaped once more`() =
        assertEquals(
            "https://example.com/%E6%B1%89/%E5%AD%97?a=%20+b",
            "https://example.com/%E6%B1%89/字?a=%20+b".forPrograms,
        )

    @Test
    fun `everything else stays as it is`() {
        listOf(
                "https://example.com/a b?c=\"d\"&e=[f]#g",
                "HTTPS://Example.com:443",
                "ytsearch:Fischotter für Anfänger",
                "--exec=x",
                "",
            )
            .forEach { assertEquals(it, it.forPrograms) }
    }

    @Test
    fun `an odd name of a website stays for the program to judge`() {
        val link = "https://-ä${"a".repeat(70)}.example/ö"

        assertEquals(link.replace("ö", "%C3%B6"), link.forPrograms)
    }
}
