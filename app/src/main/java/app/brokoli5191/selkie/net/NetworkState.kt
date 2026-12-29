package app.brokoli5191.selkie.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import androidx.core.content.getSystemService
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** The connection that the phone uses at the moment. */
data class NetworkState(
    /** Something gets through, as far as Android knows. */
    val isConnected: Boolean,
    /** It may cost money, as far as Android knows. Usually this means mobile data. */
    val isMetered: Boolean = false,
    /** Tells one network from another, for example the Wi-Fi at home from the one at work. */
    val id: Long = 0,
    /** The hotspot of another phone is one as well, although it is metered. */
    val isWifi: Boolean = false,
    /** Nothing but a VPN makes it metered. What is below that costs nothing. */
    val hasMeteredVpn: Boolean = false,
    /**
     * There is a Wi-Fi that lets nothing through before somebody has signed in, as in many hotels.
     * Until then, Android uses mobile data if it can.
     */
    val wantsLogin: Boolean = false,
) {
    companion object {
        val Offline = NetworkState(isConnected = false)
    }
}

/** The current state at once, and then every change. */
fun Context.networkStates(): Flow<NetworkState> =
    combine(usedNetworks(), wifiLogins()) { network, wantsLogin ->
            network.copy(wantsLogin = wantsLogin || network.wantsLogin)
        }
        .conflate()
        .distinctUntilChanged()

private fun Context.usedNetworks(): Flow<NetworkState> = callbackFlow {
    val manager = getSystemService<ConnectivityManager>()!!

    fun stateOf(network: Network?, capabilities: NetworkCapabilities?): NetworkState {
        if (network == null || capabilities == null) return NetworkState.Offline
        val isVpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        // Whether the internet really answers is not asked. Android checks that with servers
        // which are not reachable from everywhere. Before Android 10, a VPN that is there for some
        // addresses only does not say that the others can be reached as well.
        val hasInternet =
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                isVpn && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
        if (!hasInternet) return NetworkState.Offline
        // A login page is different. Android only speaks of one when it has found it.
        val isClosed = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        // Before Android 9, every VPN looks as if it cost money, and none says what is below it.
        val isSilent = isVpn && Build.VERSION.SDK_INT < Build.VERSION_CODES.P
        val isWifi = if (isSilent) manager.isWifiBelowVpn else capabilities.isWifi
        val isMetered = if (isSilent) manager.isActiveNetworkMetered else !capabilities.isFree
        return NetworkState(
            isConnected = !isClosed,
            isMetered = isMetered,
            id = network.networkHandle,
            isWifi = isWifi,
            hasMeteredVpn = isVpn && isMetered && manager.isFreeBelow(capabilities),
            wantsLogin = isClosed && isWifi,
        )
    }

    fun currentState(): NetworkState {
        val network = manager.activeNetwork
        return stateOf(network, network?.let(manager::getNetworkCapabilities))
    }

    val callback =
        object : ConnectivityManager.NetworkCallback() {
            // Before Android 8 there may be no onCapabilitiesChanged after this.
            override fun onAvailable(network: Network) {
                trySend(stateOf(network, manager.getNetworkCapabilities(network)))
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                trySend(stateOf(network, networkCapabilities))
            }

            override fun onLost(network: Network) {
                trySend(NetworkState.Offline)
            }
        }
    // The callback says nothing as long as there is no network at all.
    trySend(currentState())
    try {
        manager.registerDefaultNetworkCallback(callback)
    } catch (e: RuntimeException) {
        // Some phones refuse this now and then, although everything is in order.
        Log.w("NetworkState", "Nobody tells about networks, so look for them", e)
        while (true) {
            delay(LOOK_AGAIN)
            trySend(currentState())
        }
    }
    awaitClose { manager.unregisterNetworkCallback(callback) }
}
    .conflate()

private val NetworkCapabilities.isFree: Boolean
    get() = hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

/** A VPN can go through several networks at once. If one of them is mobile data, that counts. */
private val NetworkCapabilities.isWifi: Boolean
    get() =
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)

@Suppress("DEPRECATION")
private val ConnectivityManager.isWifiBelowVpn: Boolean
    get() = activeNetworkInfo?.type == ConnectivityManager.TYPE_WIFI

/**
 * Whether a metered [vpn] goes through something that costs nothing. Since Android 10, a VPN is
 * metered as long as its app does not say anything else, and many do not.
 */
@Suppress("DEPRECATION")
private fun ConnectivityManager.isFreeBelow(vpn: NetworkCapabilities): Boolean {
    val isCable =
        vpn.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) &&
            !vpn.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    return (vpn.isWifi || isCable) && allNetworks.any { getNetworkCapabilities(it)?.isFree == true }
}

/**
 * Whether the phone is in a Wi-Fi with a login page. As long as Android goes on with mobile data,
 * [usedNetworks] says nothing about it.
 */
private fun Context.wifiLogins(): Flow<Boolean> = callbackFlow {
    val manager = getSystemService<ConnectivityManager>()!!
    val callback = LoginPages { trySend(it) }
    trySend(false)
    try {
        manager.registerNetworkCallback(LoginPages.request(), callback)
    } catch (e: RuntimeException) {
        // The same as above. Without it, the downloads only say something less helpful.
        Log.w("NetworkState", "Nobody tells about login pages", e)
        awaitCancellation()
    }
    awaitClose { manager.unregisterNetworkCallback(callback) }
}
    .conflate()

/** @param onChange hears whether there is a Wi-Fi with a login page */
internal class LoginPages(private val onChange: (Boolean) -> Unit) :
    ConnectivityManager.NetworkCallback() {
    private val networks = mutableSetOf<Network>()

    override fun onAvailable(network: Network) {
        networks += network
        onChange(true)
    }

    /** It is gone, or somebody has signed in. */
    override fun onLost(network: Network) {
        networks -= network
        onChange(networks.isNotEmpty())
    }

    companion object {
        fun request(): NetworkRequest =
            NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
                .build()
    }
}

private val LOOK_AGAIN = 10.seconds
