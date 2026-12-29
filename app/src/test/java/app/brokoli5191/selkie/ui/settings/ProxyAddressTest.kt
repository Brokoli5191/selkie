package app.brokoli5191.selkie.ui.settings

import app.brokoli5191.selkie.download.withoutSecrets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProxyAddressTest {
    private fun assertProblem(problem: ProxyProblem?, vararg addresses: String) {
        for (address in addresses) assertEquals(address, problem, ProxyProblem.of(address))
    }

    @Test
    fun `accepts what yt-dlp can work with`() =
        assertProblem(
            null,
            "http://proxy.example.com",
            "http://proxy.example.com:3128/",
            " socks4://10.0.0.1:1080 ",
            "socks4a://localhost:9050",
            "SOCKS5://192.168.1.5:1080",
            "socks5h://marta:secret@proxy.example.com:1080",
            "socks5://marta:a%2Fb@h",
            "http://marta:p@ss@proxy.example.com:80",
            "http://[2001:db8::1]:3128",
            "http://[fe80::1%25wlan0]",
        )

    @Test
    fun `says that the beginning is missing or wrong`() =
        assertProblem(
            ProxyProblem.Scheme,
            "",
            "proxy.example.com",
            "192.168.1.5:1080",
            "ftp://proxy.example.com",
            "socks://proxy.example.com",
            "://proxy.example.com",
            "http:proxy.example.com",
        )

    @Test
    fun `says that a proxy with encryption does not work`() =
        assertProblem(ProxyProblem.Https, "https://proxy.example.com:443", "HTTPS://a")

    @Test
    fun `says that the server is missing`() =
        assertProblem(
            ProxyProblem.Host,
            "http://",
            "http://:3128",
            "http://marta:secret@",
            "http://marta:secret@:3128",
            "http://my proxy",
        )

    @Test
    fun `says that the port is not one`() =
        assertProblem(
            ProxyProblem.Port,
            "http://proxy.example.com:",
            "http://proxy.example.com:0",
            "http://proxy.example.com:65536",
            "http://proxy.example.com:web",
            "http://2001:db8::1",
        )

    @Test
    fun `says which characters a login cannot have`() =
        assertProblem(
            ProxyProblem.Login,
            "http://marta:a/b@proxy.example.com",
            "http://marta:a?b@proxy.example.com",
            "http://marta:a#b@proxy.example.com",
        )

    @Test
    fun `a login can always be hidden`() {
        val address = "socks5://marta:it's a \"secret\"@192.168.1.5:1080".withSafeLogin()

        assertEquals("socks5://marta:it%27s%20a%20%22secret%22@192.168.1.5:1080", address)
        assertNull(ProxyProblem.of(address))
        assertEquals("socks5://***@192.168.1.5:1080", address.withoutSecrets())
        for (other in listOf("", "http://h:80", "http://marta:s%20@h", "http://[::1]:80")) {
            assertEquals(other, other.withSafeLogin())
        }
    }

    @Test
    fun `a hidden login comes back when the address is saved`() {
        val stored = "socks5://marta:se\$cret@192.168.1.5:1080"

        assertEquals(
            "socks5h://marta:se\$cret@10.0.0.1",
            "socks5h://***@10.0.0.1".withLoginOf(stored),
        )
        assertEquals("http://eva:x@h", "http://eva:x@h".withLoginOf(stored))
        assertEquals("http://h", "http://h".withLoginOf(stored))
        assertEquals("http://***@h", "http://***@h".withLoginOf(stored = "http://h"))
    }
}
