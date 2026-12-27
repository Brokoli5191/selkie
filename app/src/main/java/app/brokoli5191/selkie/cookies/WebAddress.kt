package app.brokoli5191.selkie.cookies

import app.brokoli5191.selkie.links.findLinks
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The address of a website in something that a person has written or copied. A bare `instagram.com`
 * is one, and so is a link with a text around it.
 *
 * @return an address with encryption, because people type their passwords there, or null if there
 *   is none in [text]
 */
fun findWebAddress(text: String): String? {
    val link = findLinks(text).firstOrNull() ?: text.trim().takeIf(BareAddress::matches)
    return link?.let { encrypted(if ("://" in it) it else "https://$it") }
}

// Not everything with a dot in it is an address: neither is mail@example.com nor file:///a.txt.
private val BareAddress = Regex("""[\p{L}\p{N}_-]+(\.[\p{L}\p{N}_-]+)+(:\d+)?/?""")

/** The same address with encryption. Null if [address] does not belong to a website at all. */
fun encrypted(address: String): String? =
    // A name and a password in front of the host are only there to deceive people.
    address.toHttpUrlOrNull()?.newBuilder()?.scheme("https")?.username("")?.password("")?.toString()

/** The host of an address, for example `www.instagram.com`. Empty if it has none. */
fun hostOf(address: String): String = address.toHttpUrlOrNull()?.host.orEmpty()

/** The first page of the website that [address] leads to. */
fun homeOf(address: String): String = address.toHttpUrlOrNull()?.resolve("/")?.toString() ?: address

/**
 * What people call the website: `instagram.com` for the host `www.instagram.com`. A login is valid
 * for all of it. Reads a file when it is called for the first time.
 */
fun websiteOf(host: String): String {
    val name = host.removePrefix(".")
    return "https://$name".toHttpUrlOrNull()?.topPrivateDomain() ?: name
}
