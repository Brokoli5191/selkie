package app.brokoli5191.selkie.net

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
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

    @SuppressLint("InlinedApi") // Older versions do not ask.
    private fun needsPermission() =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            ContextCompat.checkSelfPermission(context, PERMISSION) !=
                PackageManager.PERMISSION_GRANTED

    /** What is behind a VPN or mobile data can always be reached. */
    private fun isConnectedToOne(): Boolean {
        val manager = context.getSystemService<ConnectivityManager>()!!
        val network = manager.activeNetwork?.let(manager::getNetworkCapabilities) ?: return false
        return !network.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            (network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                network.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
    }

    /** Whether Android keeps Selkie from what is behind [link]. */
    suspend fun blocks(link: String): Boolean =
        needsPermission() && isConnectedToOne() && isIn(proxy.ifEmpty { link })

    /** Whether the proxy cannot work before the user has agreed. */
    suspend fun needsPermissionForProxy(): Boolean = needsPermission() && isIn(proxy)

    private suspend fun isIn(address: String): Boolean {
        val host = hostIn(address)
        // Android does not even look for these without the permission.
        if (host.endsWith(".local", ignoreCase = true)) return true
        if (host.isEmpty()) return false
        return withContext(Dispatchers.IO) {
            runCatching { addressesOf(host) }.getOrDefault(emptyList()).any { it.isLocal }
        }
    }

    companion object {
        /** People know it as "nearby devices". */
        @SuppressLint("InlinedApi") const val PERMISSION = Manifest.permission.ACCESS_LOCAL_NETWORK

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

/** Whether Android counts it as a part of the local network. */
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
