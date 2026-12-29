package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import app.brokoli5191.selkie.R

/** What is wrong with the address of a proxy. */
enum class ProxyProblem(@get:StringRes val message: Int) {
    Scheme(R.string.proxy_problem_scheme),
    /** The Python in the app has none of the libraries that yt-dlp needs for it. */
    Https(R.string.proxy_problem_https),
    Host(R.string.proxy_problem_host),
    Port(R.string.proxy_problem_port),
    /** A character in the login ends the address too early. */
    Login(R.string.proxy_problem_login);

    companion object {
        private val SCHEMES = setOf("http", "socks4", "socks4a", "socks5", "socks5h")
        private val ADDRESS = Regex("""([^:/]*)://([^/?#]*)(.*)""")
        private val SERVER = Regex("""(?:\[[\w:.%]+]|[^\s:\[\]]+)(?::(.*))?""")

        /** Null if yt-dlp can work with [address], as far as anybody can tell without trying. */
        fun of(address: String): ProxyProblem? {
            val parts = ADDRESS.matchEntire(address.trim()) ?: return Scheme
            val (scheme, place, rest) = parts.destructured
            when (scheme.lowercase()) {
                "https" -> return Https
                !in SCHEMES -> return Scheme
            }
            if ('@' in rest) return Login
            val server = SERVER.matchEntire(place.substringAfterLast('@')) ?: return Host
            val port = server.groups[1]?.value ?: return null
            return if (port.toIntOrNull() in 1..65_535) null else Port
        }
    }
}

private val LOGIN = Regex("""(?<=://)[^/?#]*(?=@)""")

/** Behind these, nobody could tell in a log that there is still a part of the login. */
private val ENDS_OF_WORDS = Regex("""[\s'"]""")

/**
 * Puts the login of [stored] back where this address has only stars, because it was shown without
 * the login.
 */
fun String.withLoginOf(stored: String): String {
    val login = LOGIN.find(stored)?.value ?: return this
    return replaceFirst("://***@", "://$login@")
}

/** The same address with a login that can be hidden, see [ENDS_OF_WORDS]. */
fun String.withSafeLogin(): String =
    replace(LOGIN) { login ->
        login.value.replace(ENDS_OF_WORDS) { char ->
            char.value.encodeToByteArray().joinToString("") { "%%%02X".format(it) }
        }
    }
