package app.brokoli5191.selkie.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.os.Build
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.util.ReflectionHelpers

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class NetworkStateTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService<ConnectivityManager>()!!
    private val shadow = shadowOf(manager)
    private val states = mutableListOf<NetworkState>()

    private val wifi = ShadowNetwork.newInstance(101)
    private val mobile = ShadowNetwork.newInstance(102)
    private val free =
        capabilities(
            NetworkCapabilities.NET_CAPABILITY_INTERNET,
            NetworkCapabilities.NET_CAPABILITY_NOT_METERED,
        )
    private val metered = capabilities(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    @Before
    fun setUp() {
        shadow.clearAllNetworks()
        shadow.setActiveNetworkInfo(null)
    }

    private fun capabilities(vararg which: Int): NetworkCapabilities =
        ShadowNetworkCapabilities.newInstance().also { capabilities ->
            shadowOf(capabilities).clearCapabilities()
            which.forEach { shadowOf(capabilities).addCapability(it) }
        }

    private fun TestScope.collect() =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            context.networkStates().collect { states += it }
        }

    private fun callback() = shadow.networkCallbacks.single()

    private fun connect(network: Network, capabilities: NetworkCapabilities) {
        shadow.setNetworkCapabilities(network, capabilities)
        callback().onAvailable(network)
        callback().onCapabilitiesChanged(network, capabilities)
    }

    /** Before anybody listens. */
    private fun startOnWifi(capabilities: NetworkCapabilities) {
        shadow.setActiveNetworkInfo(
            ShadowNetworkInfo.newInstance(
                NetworkInfo.DetailedState.CONNECTED,
                ConnectivityManager.TYPE_WIFI,
                0,
                true,
                NetworkInfo.State.CONNECTED,
            ),
        )
        shadow.setNetworkCapabilities(manager.activeNetwork, capabilities)
    }

    // There is only one Android in the tests, so this one pretends to be older.
    private fun withAndroid(version: Int, block: () -> Unit) {
        val real = Build.VERSION.SDK_INT
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", version)
        try {
            block()
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", real)
        }
    }

    // Android calls nobody back as long as there is no network.
    @Test
    fun `says at once that there is no network`() = runTest {
        collect()

        assertEquals(listOf(NetworkState.Offline), states)
    }

    @Test
    fun `says at once what the network is like`() = runTest {
        startOnWifi(free)

        collect()

        assertTrue(states.single().isConnected)
        assertFalse(states.single().isMetered)
    }

    @Test
    fun `tells mobile data from Wi-Fi`() = runTest {
        collect()

        connect(wifi, free)
        connect(mobile, metered)

        val (offline, first, second) = states
        assertEquals(NetworkState.Offline, offline)
        assertFalse(first.isMetered)
        assertTrue(second.isMetered)
        assertTrue(first.id != second.id)
    }

    @Test
    fun `is offline between two networks`() = runTest {
        collect()
        connect(wifi, free)

        callback().onLost(wifi)
        connect(mobile, metered)

        assertEquals(listOf(false, true, false, true), states.map { it.isConnected })
    }

    @Test
    fun `notices when Wi-Fi turns out to cost money`() = runTest {
        collect()
        connect(wifi, free)

        callback().onCapabilitiesChanged(wifi, metered)

        assertTrue(states.last().isMetered)
    }

    @Test
    fun `says nothing if only the signal gets weaker`() = runTest {
        collect()
        connect(wifi, free)
        val before = states.size

        val weaker = NetworkCapabilities(free)
        shadowOf(weaker).setLinkDownstreamBandwidthKbps(10)
        callback().onCapabilitiesChanged(wifi, weaker)

        assertEquals(before, states.size)
    }

    @Test
    fun `a network without internet does not count`() = runTest {
        collect()

        connect(wifi, capabilities(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))

        assertEquals(listOf(NetworkState.Offline), states)
    }

    @Test
    fun `gets over a network that is gone before anybody can look at it`() = runTest {
        collect()

        callback().onAvailable(wifi)
        assertFalse(states.last().isConnected)

        callback().onCapabilitiesChanged(wifi, free)
        assertTrue(states.last().isConnected)
    }

    @Test
    fun `a VPN over Wi-Fi is as good as Wi-Fi`() = runTest {
        collect()
        shadowOf(free).addTransportType(NetworkCapabilities.TRANSPORT_VPN)

        connect(ShadowNetwork.newInstance(103), free)

        assertEquals(listOf(true, false), states.last().run { listOf(isConnected, isMetered) })
    }

    // Vpn.java of Android 7 and 8 never sets NOT_METERED, whatever is below the VPN. Only
    // isActiveNetworkMetered() knows it there.
    @Test
    fun `a VPN over Wi-Fi costs nothing on Android 8 either`() = runTest {
        shadowOf(metered).addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        startOnWifi(metered)
        assertFalse(manager.isActiveNetworkMetered)

        withAndroid(Build.VERSION_CODES.O) { collect() }

        assertTrue(states.last().isConnected)
        assertFalse(states.last().isMetered)
    }

    @Test
    fun `stops listening when nobody is interested any more`() = runTest {
        val job = collect()

        job.cancelAndJoin()

        assertTrue(shadow.networkCallbacks.isEmpty())
    }
}
