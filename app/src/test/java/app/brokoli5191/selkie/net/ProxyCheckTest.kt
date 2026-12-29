package app.brokoli5191.selkie.net

import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.fakeSettings
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyCheckTest {
    private val settings = fakeSettings()
    private var isOnline = true

    private fun use(proxy: String) {
        settings[Connection.Proxy] = proxy
        settings[Connection.UseProxy] = true
    }

    @Test
    fun `finds out whether somebody answers`() = runBlocking {
        val check = ProxyCheck(settings, { isOnline })
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        use("socks5://mira:p%40ss@127.0.0.1:${server.localPort}")
        assertFalse(check.isUnreachable())

        server.close()
        assertTrue(check.isUnreachable())

        isOnline = false
        assertFalse("The phone has no connection itself", check.isUnreachable())
        isOnline = true
        settings[Connection.UseProxy] = false
        assertFalse("Nobody uses it", check.isUnreachable())
    }

    @Test
    fun `looks where the programs look`() = runBlocking {
        val asked = mutableListOf<String>()
        val check =
            ProxyCheck(settings, { isOnline }) { host, port ->
                asked += "$host:$port"
                throw IOException()
            }
        for (address in
            listOf(
                "http://proxy.example:3128/",
                "http://mira:1234@proxy.example",
                " SOCKS5h://proxy.example ",
                "socks4a://[::1]:9050",
                "http://[2001:db8::1]",
            )) {
            use(address)
            assertTrue(address, check.isUnreachable())
        }

        val places =
            listOf("proxy.example:3128", "proxy.example:80", "proxy.example:1080") +
                listOf("::1:9050", "2001:db8::1:80")
        assertEquals(places, asked)
    }
}
