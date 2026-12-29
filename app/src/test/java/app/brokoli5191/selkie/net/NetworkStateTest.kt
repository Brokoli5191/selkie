package app.brokoli5191.selkie.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.os.Build
import android.os.Looper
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
    private val vpn = ShadowNetwork.newInstance(103)
    private val free =
        capabilities(
                NetworkCapabilities.NET_CAPABILITY_INTERNET,
                NetworkCapabilities.NET_CAPABILITY_NOT_METERED,
            )
            .through(NetworkCapabilities.TRANSPORT_WIFI)
    private val metered = internet().through(NetworkCapabilities.TRANSPORT_CELLULAR)
    private val hotspot = internet().through(NetworkCapabilities.TRANSPORT_WIFI)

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

    private fun internet() = capabilities(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    private fun NetworkCapabilities.through(vararg transports: Int): NetworkCapabilities = also {
        transports.forEach { shadowOf(this).addTransportType(it) }
    }

    /**
     * What Android says before somebody has filled in the page of the hotel. It only tells those
     * about it whose request fits in every detail, and each version adds some of its own.
     */
    private fun withLoginPage(transport: Int) =
        capabilities(
                NetworkCapabilities.NET_CAPABILITY_INTERNET,
                *LoginPages.request().capabilities,
            )
            .through(transport)

    private fun TestScope.collect() =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            context.networkStates().collect { states += it }
        }

    /** The one that hears about the network in use. The other one waits for login pages. */
    private fun callback() = shadow.networkCallbacks.single { it !is LoginPages }

    /** A network that is there as well. Android only tells those about it who have asked for it. */
    private fun appear(network: Network, capabilities: NetworkCapabilities) {
        shadow.addNetwork(network, null)
        shadow.setNetworkCapabilities(network, capabilities)
        shadowOf(Looper.getMainLooper()).idle()
    }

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
        assertTrue(first.isWifi)
        assertTrue(second.isMetered)
        assertFalse(second.isWifi)
        assertTrue(first.id != second.id)
    }

    // Whoever sees the symbol in the status bar does not want to hear that Wi-Fi is missing.
    @Test
    fun `the hotspot of another phone is a Wi-Fi as well`() = runTest {
        collect()

        connect(wifi, hotspot)

        assertTrue(states.last().isMetered)
        assertTrue(states.last().isWifi)
        assertFalse(states.last().hasMeteredVpn)
    }

    @Test
    fun `a cable costs nothing and is no Wi-Fi`() = runTest {
        collect()

        connect(
            wifi,
            capabilities(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET,
                    NetworkCapabilities.NET_CAPABILITY_NOT_METERED,
                )
                .through(NetworkCapabilities.TRANSPORT_ETHERNET),
        )

        assertTrue(states.last().isConnected)
        assertFalse(states.last().isMetered)
        assertFalse(states.last().isWifi)
    }

    @Test
    fun `nothing gets through before somebody has signed in`() = runTest {
        collect()

        connect(wifi, withLoginPage(NetworkCapabilities.TRANSPORT_WIFI))
        assertFalse(states.last().isConnected)
        assertTrue(states.last().wantsLogin)

        callback().onCapabilitiesChanged(wifi, free)
        assertTrue(states.last().isConnected)
        assertFalse(states.last().wantsLogin)
    }

    // The page of a provider when a prepaid card is empty. That has nothing to do with Wi-Fi.
    @Test
    fun `mobile data with a page of its own is not there either`() = runTest {
        collect()

        connect(mobile, withLoginPage(NetworkCapabilities.TRANSPORT_CELLULAR))

        assertFalse(states.last().isConnected)
        assertFalse(states.last().wantsLogin)
    }

    @Test
    fun `hears about a login page while Android goes on with mobile data`() = runTest {
        collect()
        connect(mobile, metered)

        appear(wifi, withLoginPage(NetworkCapabilities.TRANSPORT_WIFI))
        assertTrue(states.last().run { isConnected && isMetered && wantsLogin })

        appear(wifi, free)
        assertTrue(states.last().run { isConnected && isMetered && !wantsLogin })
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

        connect(vpn, free.through(NetworkCapabilities.TRANSPORT_VPN))

        assertEquals(listOf(true, false), states.last().run { listOf(isConnected, isMetered) })
    }

    // Since Android 10, that is what a VPN gets whose app says nothing about it.
    @Test
    fun `knows if only the VPN counts as mobile data`() = runTest {
        val costly =
            internet()
                .through(NetworkCapabilities.TRANSPORT_VPN, NetworkCapabilities.TRANSPORT_WIFI)
        collect()

        appear(wifi, free)
        connect(vpn, costly)
        assertTrue(states.last().run { isMetered && hasMeteredVpn })

        appear(wifi, hotspot)
        connect(vpn, costly)
        assertTrue(states.last().run { isMetered && isWifi && !hasMeteredVpn })

        // It may take either, and nobody has allowed the second one.
        appear(wifi, free)
        connect(vpn, costly.through(NetworkCapabilities.TRANSPORT_CELLULAR))
        assertTrue(states.last().run { isMetered && !isWifi && !hasMeteredVpn })
    }

    // Vpn.java of Android 7 and 8 never sets NOT_METERED, whatever is below the VPN. Only
    // isActiveNetworkMetered() knows it there.
    @Test
    fun `a VPN over Wi-Fi costs nothing on Android 8 either`() = runTest {
        startOnWifi(internet().through(NetworkCapabilities.TRANSPORT_VPN))
        assertFalse(manager.isActiveNetworkMetered)

        withAndroid(Build.VERSION_CODES.O) { collect() }

        assertTrue(states.last().isConnected)
        assertFalse(states.last().isMetered)
        assertTrue(states.last().isWifi)
    }

    // Android 9 calls nobody back when the network below such a VPN changes. A free one may have
    // turned into mobile data by then, so it does not count as free.
    @Test
    fun `a VPN that does not say what is below it costs money on Android 9`() = runTest {
        startOnWifi(internet().through(NetworkCapabilities.TRANSPORT_VPN))

        withAndroid(Build.VERSION_CODES.P) { collect() }

        assertTrue(states.last().run { isMetered && !isWifi && !hasMeteredVpn })
    }

    @Test
    fun `stops listening when nobody is interested any more`() = runTest {
        val job = collect()

        job.cancelAndJoin()

        assertTrue(shadow.networkCallbacks.isEmpty())
    }
}
