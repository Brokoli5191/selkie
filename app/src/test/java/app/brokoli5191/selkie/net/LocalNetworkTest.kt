package app.brokoli5191.selkie.net

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo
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

    private fun connectTo(vararg transports: Int) {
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
