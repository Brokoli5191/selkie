package app.brokoli5191.selkie.net

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.RouteInfo
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Settings
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The devices in the same network, such as a NAS or a proxy at home. From version 17 on, Android
 * lets an app and the programs that it starts reach them only if the user agrees. Until then nobody
 * answers, and that looks like a broken connection.
 */
class LocalNetwork(
    private val context: Context,
    private val settings: Settings,
    private val addressesOf: (host: String) -> List<InetAddress> = {
        InetAddress.getAllByName(it).asList()
    },
) {
    private val proxy: String
        get() = if (settings[Connection.UseProxy]) settings[Connection.Proxy] else ""

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.CINNAMON_BUN) // Older versions do not ask.
    private fun needsPermission() =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            ContextCompat.checkSelfPermission(context, PERMISSION) !=
                PackageManager.PERMISSION_GRANTED

    /** Whether Android keeps Selkie from what is behind [link]. */
    suspend fun blocks(link: String): Boolean {
        if (!needsPermission()) return false
        val manager = context.getSystemService<ConnectivityManager>()!!
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        // What is behind mobile data can always be reached. A VPN has what is below it as well.
        if (NEARBY.none(capabilities::hasTransport)) return false
        val properties = manager.getLinkProperties(network)
        val host = hostIn(proxy.ifEmpty { link })
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            return properties != null && find(host).any { it.isLocal && !properties.takes(it) }
        }
        return isLocalName(host) ||
            find(host).any { it.isLocal || properties?.isNextTo(it) == true }
    }

    /** Whether the proxy cannot work before the user has agreed. */
    suspend fun needsPermissionForProxy(): Boolean {
        val host = hostIn(proxy)
        return needsPermission() && (isLocalName(host) || find(host).any { it.isLocal })
    }

    /** Without the permission, Android does not even look for the address of such a name. */
    private fun isLocalName(host: String) = host.endsWith(".local", ignoreCase = true)

    private suspend fun find(host: String): List<InetAddress> =
        if (host.isEmpty()) emptyList()
        else
            withContext(Dispatchers.IO) {
                runCatching { addressesOf(host) }.getOrDefault(emptyList())
            }

    companion object {
        /** People know it as "nearby devices". */
        @SuppressLint("InlinedApi") const val PERMISSION = Manifest.permission.ACCESS_LOCAL_NETWORK

        private val NEARBY =
            listOf(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_ETHERNET)

        /** A proxy can have any scheme or none, and a login in front of it. */
        internal fun hostIn(address: String): String {
            val place =
                address
                    .trim()
                    .substringAfter("://")
                    .takeWhile { it !in "/?#" }
                    .substringAfterLast('@')
            return if (place.startsWith('[')) place.drop(1).substringBefore(']')
            else place.substringBefore(':')
        }
    }
}

/** Whether [address] is in the same network, whatever it begins with. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun LinkProperties.isNextTo(address: InetAddress): Boolean =
    address is Inet6Address &&
        linkAddresses.any { own ->
            own.address is Inet6Address &&
                own.prefixLength > 0 &&
                IpPrefix(own.address, own.prefixLength).contains(address)
        }

/** Whether a VPN takes [address]. Some of them take only a few and leave the others alone. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun LinkProperties.takes(address: InetAddress): Boolean {
    val route = routes.filter { it.matches(address) }.maxByOrNull { it.destination.prefixLength }
    return route != null && route.type != RouteInfo.RTN_THROW
}

/** Whether Android counts it as a part of every local network. */
internal val InetAddress.isLocal: Boolean
    get() =
        when {
            isLoopbackAddress -> false
            isSiteLocalAddress || isLinkLocalAddress || isMulticastAddress -> true
            // 100.64.0.0/10, which is meant for providers.
            this is Inet4Address -> address[0] == 100.toByte() && address[1] in 64..127
            // fc00::/7, which routers give to the devices at home.
            this is Inet6Address -> address[0].toInt() and 0xfe == 0xfc
            else -> false
        }
