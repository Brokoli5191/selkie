package app.brokoli5191.selkie.net

import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Settings
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Finds out whether nothing comes in because the proxy is switched off or far away. yt-dlp and
 * gallery-dl only say that somebody has refused a connection, and that sounds like the website.
 */
class ProxyCheck(
    private val settings: Settings,
    private val isOnline: suspend () -> Boolean,
    private val connect: (host: String, port: Int) -> Unit = { host, port ->
        Socket().use { it.connect(InetSocketAddress(host, port), PATIENCE) }
    },
) {
    /** Whether there is a proxy and nobody answers there, although the phone is online. */
    suspend fun isUnreachable(): Boolean {
        val address = settings[Connection.Proxy]
        if (!settings[Connection.UseProxy] || address.isBlank() || !isOnline()) return false
        return withContext(Dispatchers.IO) {
            runCatching { connect(LocalNetwork.hostIn(address), portIn(address)) }.isFailure
        }
    }

    internal companion object {
        private val PATIENCE = 10.seconds.inWholeMilliseconds.toInt()
        private val PORT = Regex(""":(\d+)(?:[/?#].*)?$""")

        /** Without one in the address, yt-dlp and gallery-dl take the usual one. */
        fun portIn(address: String): Int {
            val place = address.trim()
            return PORT.find(place)?.groupValues?.get(1)?.toIntOrNull()
                ?: if (place.startsWith("socks", ignoreCase = true)) 1080 else 80
        }
    }
}
