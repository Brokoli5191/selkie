package app.brokoli5191.selkie.net

import android.app.Application
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.net.RouteInfo
import android.os.Build
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.ui.fakeSettings
import java.net.InetAddress
import java.net.UnknownHostException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter.from

@RunWith(RobolectricTestRunner::class)
class LocalNetworkTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val settings = fakeSettings()
    private val lookedUp = mutableListOf<String>()
    private val names = mapOf("nas.example.org" to "192.168.1.20", "example.com" to "93.184.215.14")

    private val network =
        LocalNetwork(application, settings) { host ->
            lookedUp += host
            val address = names[host] ?: host.takeUnless { it.any(Char::isLetter) && ':' !in it }
            listOf(InetAddress.getByName(address ?: throw UnknownHostException(host)))
        }

    @Before fun connectToWifi() = connectTo(NetworkCapabilities.TRANSPORT_WIFI)

    private fun connectTo(vararg transports: Int, properties: LinkProperties? = null) {
        val manager = application.getSystemService<ConnectivityManager>()!!
        shadowOf(manager)
            .setActiveNetworkInfo(
                ShadowNetworkInfo.newInstance(
                    NetworkInfo.DetailedState.CONNECTED,
                    ConnectivityManager.TYPE_WIFI,
                    0,
                    true,
                    NetworkInfo.State.CONNECTED,
                ),
            )
        val capabilities = ShadowNetworkCapabilities.newInstance()
        transports.forEach(shadowOf(capabilities)::addTransportType)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, capabilities)
        shadowOf(manager).setLinkProperties(manager.activeNetwork, properties)
    }

    /** A VPN on top of a Wi-Fi that takes what belongs to [taken], but nothing of [left]. */
    private fun connectToVpn(vararg taken: String, left: List<String> = emptyList()) {
        val properties = LinkProperties()
        taken.forEach { properties.addRoute(route(it, RouteInfo.RTN_UNICAST)) }
        left.forEach { properties.addRoute(route(it, RouteInfo.RTN_THROW)) }
        connectTo(
            NetworkCapabilities.TRANSPORT_WIFI,
            NetworkCapabilities.TRANSPORT_VPN,
            properties = properties,
        )
    }

    private fun route(prefix: String, type: Int): RouteInfo {
        val (address, length) = prefix.split('/')
        return ReflectionHelpers.callConstructor(
            RouteInfo::class.java,
            from(IpPrefix::class.java, IpPrefix(InetAddress.getByName(address), length.toInt())),
            from(InetAddress::class.java, null),
            from(String::class.java, null),
            from(Int::class.javaPrimitiveType, type),
        )
    }

    private fun blocks(link: String) = runBlocking { network.blocks(link) }

    private fun allow() = shadowOf(application).grantPermissions(LocalNetwork.PERMISSION)

    // There is only one Android in the tests, so this one pretends to be older.
    private fun onAndroid(version: Int, block: () -> Unit) {
        val real = Build.VERSION.SDK_INT
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", version)
        try {
            block()
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", real)
        }
    }

    @Test
    fun `a device at home cannot be reached before the user agrees`() {
        for (link in
            listOf(
                "http://192.168.1.20/otters.mp4",
                "http://marta:secret@192.168.1.20:8080/otters.mp4",
                "http://[fd12:3456::20]:8080/otters.mp4",
                "https://nas.example.org/otters.mp4",
                "http://nas.local/otters.mp4",
            )) {
            assertTrue(link, blocks(link))
        }
    }

    @Test
    fun `websites and the phone itself can always be reached`() {
        for (link in
            listOf(
                "https://example.com/watch",
                "http://127.0.0.1:8080/otters.mp4",
                "http://[::1]/otters.mp4",
                "https://nobody-knows.example/",
                "",
            )) {
            assertFalse(link, blocks(link))
        }
    }

    // Android does not answer that without the permission.
    @Test
    fun `nobody asks for the address of a local name`() {
        blocks("http://nas.local/otters.mp4")

        assertEquals(emptyList<String>(), lookedUp)
    }

    @Test
    fun `nothing is in the way once the user has agreed`() {
        allow()

        assertFalse(blocks("http://192.168.1.20/otters.mp4"))
        assertEquals(emptyList<String>(), lookedUp)
    }

    @Test
    fun `older versions of Android let everybody in`() =
        onAndroid(Build.VERSION_CODES.BAKLAVA) {
            assertFalse(blocks("http://192.168.1.20/otters.mp4"))
            assertEquals(emptyList<String>(), lookedUp)
        }

    // A wrong explanation would be worse than none.
    @Test
    fun `Android does not block what is behind mobile data or a VPN`() {
        connectTo(NetworkCapabilities.TRANSPORT_CELLULAR)
        assertFalse(blocks("http://10.0.0.20/otters.mp4"))

        connectTo(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_VPN)
        assertFalse(blocks("http://10.0.0.20/otters.mp4"))
    }

    // Many of them only take the devices at work, or the questions for addresses.
    @Test
    fun `a VPN does not help with what it leaves to the Wi-Fi`() {
        connectToVpn("10.0.0.0/8")
        assertTrue(blocks("http://192.168.1.20/otters.mp4"))
        assertFalse(blocks("http://10.0.0.20/otters.mp4"))

        connectToVpn("0.0.0.0/0", "::/0")
        assertFalse(blocks("http://192.168.1.20/otters.mp4"))
        assertFalse(blocks("http://[fd12:3456::20]/otters.mp4"))

        connectToVpn("0.0.0.0/0", "::/0", left = listOf("192.168.0.0/16"))
        assertTrue(blocks("http://192.168.1.20/otters.mp4"))
        assertFalse(blocks("http://10.0.0.20/otters.mp4"))
    }

    // Android asks the name server of the VPN for it, permission or not.
    @Test
    fun `a VPN looks for local names like for all others`() {
        connectToVpn("10.0.0.0/8")

        assertFalse(blocks("http://nas.local/otters.mp4"))
        assertEquals(listOf("nas.local"), lookedUp)
    }

    // Where every device has an address for the whole internet.
    @Test
    fun `the neighbors count, whatever their addresses begin with`() {
        val own =
            ReflectionHelpers.callConstructor(
                LinkAddress::class.java,
                from(String::class.java, "2a02:8388:1:2::5/64"),
            )
        val properties = LinkProperties().apply { setLinkAddresses(listOf(own)) }
        connectTo(NetworkCapabilities.TRANSPORT_WIFI, properties = properties)

        assertTrue(blocks("http://[2a02:8388:1:2::20]/otters.mp4"))
        assertFalse(blocks("http://[2a02:8388:1:3::20]/otters.mp4"))
        assertFalse(blocks("https://example.com/watch"))
    }

    // The proxy looks for the website, so the network must not hear its name.
    @Test
    fun `with a proxy, only the way to the proxy counts`() {
        settings[Connection.UseProxy] = true
        settings[Connection.Proxy] = "socks5h://marta:secret@192.168.1.2:1080"
        assertTrue(blocks("https://example.com/watch"))

        settings[Connection.Proxy] = "http://example.com:3128"
        assertFalse(blocks("http://192.168.1.20/otters.mp4"))

        assertEquals(listOf("192.168.1.2", "example.com"), lookedUp)
    }

    @Test
    fun `a proxy at home needs the permission wherever the phone is`() = runBlocking {
        connectTo(NetworkCapabilities.TRANSPORT_CELLULAR)
        settings[Connection.Proxy] = "http://192.168.1.2:3128"
        assertFalse(network.needsPermissionForProxy())

        settings[Connection.UseProxy] = true
        assertTrue(network.needsPermissionForProxy())

        settings[Connection.Proxy] = "socks5h://localhost:9050"
        assertFalse(network.needsPermissionForProxy())
    }

    @Test
    fun `knows which addresses belong to a local network`() {
        val local =
            listOf("10.1.2.3", "172.16.0.1", "172.31.255.254", "192.168.0.1", "169.254.1.1") +
                listOf("100.64.0.1", "100.127.255.254", "224.0.0.251", "239.255.255.250") +
                listOf("fe80::1", "fc00::1", "fdff::1", "ff02::fb")
        val others =
            listOf("127.0.0.1", "8.8.8.8", "172.15.0.1", "172.32.0.1", "100.63.255.255") +
                listOf("100.128.0.1", "192.169.0.1", "::1", "2001:4860:4860::8888")

        assertEquals(local, (local + others).filter { InetAddress.getByName(it).isLocal })
    }
}
