package app.brokoli5191.selkie.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import kotlinx.coroutines.channels.awaitClose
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
        // Whether the internet really answers is not asked. Android checks that with servers
        // which are not reachable from everywhere.
        val isConnected =
            capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        if (network == null || capabilities == null || !isConnected) return NetworkState.Offline
        return NetworkState(
            isConnected = true,
            isMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            id = network.networkHandle,
        )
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
    val current = manager.activeNetwork
    trySend(stateOf(current, current?.let(manager::getNetworkCapabilities)))
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}
    .conflate()
    .distinctUntilChanged()
