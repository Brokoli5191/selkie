package app.brokoli5191.selkie.cookies

import android.webkit.CookieManager
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

// For browsers whose database cannot be read. All they tell is what they would send to an address.

/** The names and values of the cookies that the browser would send to this [address]. */
internal fun CookieManager.cookiesAt(address: String): Map<String, String> =
    getCookie(address)
        .orEmpty()
        .split("; ")
        .filter { '=' in it }
        .map { it.substringBefore('=') to it.substringAfter('=') }
        // If there are two with the same name, the one that fits better comes first.
        .distinctBy { it.first }
        .toMap()

/**
 * The cookies that the browser has for this [address]. For whom they are becomes clear from where
 * else it would send them.
 */
internal fun CookieManager.cookiesFor(address: String): List<Cookie> {
    val url = address.toHttpUrlOrNull() ?: return emptyList()
    val website = websiteOf(url.host)
    return pathsOf(url.encodedPath)
        .flatMap { path ->
            // Nobody has given a cookie to this one alone.
            val forAll = cookiesAt("${url.scheme}://selkie.$website$path")
            cookiesAt("${url.scheme}://${url.host}$path").map { (name, value) ->
                Cookie(
                    host = if (forAll[name] == value) ".$website" else url.host,
                    name = name,
                    value = value,
                    path = path,
                    isSecure = url.isHttps,
                )
            }
        }
        // It comes back with every longer path. With another value it is another cookie.
        .distinctBy { it.name to it.value }
}

/** Where the cookies for this [path] can come from, the shortest one first. */
private fun pathsOf(path: String): List<String> {
    val folders = path.indices.filter { path[it] == '/' }
    return (folders.flatMap { listOf(path.take(it), path.take(it + 1)) } + path)
        .filter { it.isNotEmpty() }
        .distinct()
}
