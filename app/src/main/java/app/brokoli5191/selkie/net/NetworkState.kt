package app.brokoli5191.selkie.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import androidx.core.content.getSystemService
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** The connection that the phone uses at the moment. */
data class NetworkState(
    val isConnected: Boolean,
    /** It may cost money, as far as Android knows. Usually this means mobile data. */
    val isMetered: Boolean = false,
    /** Tells one network from another, for example the Wi-Fi at home from the one at work. */
    val id: Long = 0,
) {
    companion object {
        val Offline = NetworkState(isConnected = false)
    }
}

/** The current state at once, and then every change. */
fun Context.networkStates(): Flow<NetworkState> = callbackFlow {
    val manager = getSystemService<ConnectivityManager>()!!

    fun stateOf(network: Network?, capabilities: NetworkCapabilities?): NetworkState {
        if (network == null || capabilities == null) return NetworkState.Offline
        val isVpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        // Whether the internet really answers is not asked. Android checks that with servers
        // which are not reachable from everywhere. Before Android 10, a VPN that is there for some
        // addresses only does not say that the others can be reached as well.
        val isConnected =
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                isVpn && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
        if (!isConnected) return NetworkState.Offline
        return NetworkState(
            isConnected = true,
            isMetered =
                // Before Android 9, every VPN looks as if it cost money.
                if (isVpn && Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    manager.isActiveNetworkMetered
                } else {
                    !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                },
            id = network.networkHandle,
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
    .distinctUntilChanged()

private val LOOK_AGAIN = 10.seconds
