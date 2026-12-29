package app.brokoli5191.selkie.cookies

import app.brokoli5191.selkie.database.CookieProfileDao
import app.brokoli5191.selkie.database.objects.CookieProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A website that somebody has opened in the built-in browser to sign in there. */
data class Website(
    /** For example `instagram.com`, see [websiteOf]. */
    val name: String,
    /** Where to sign in again. */
    val address: String,
    /** Only those that are still valid. Without any, nobody is signed in. */
    val cookieCount: Int = 0,
    /** In milliseconds since 1970, or null if nobody knows. */
    val lastVisit: Long? = null,
)

/** Keeps a list of the websites whose cookies are in the [store]: one profile for each of them. */
class Websites(private val store: CookieStore, private val profiles: CookieProfileDao) {
    private val remembering = Mutex()

    /**
     * Puts the websites of these [addresses] on the list. Those that have not left a cookie are not
     * worth an entry.
     *
     * @return how many of them have left one
     */
    suspend fun remember(addresses: Collection<String>): Int = remembering.withLock {
        val now = System.currentTimeMillis()
        val withCookies =
            store
                .export(addresses)
                .filter { it.isValid(now) }
                .mapTo(mutableSetOf()) { websiteOf(it.host) }
        val signedIn = addresses.byWebsite().filterKeys { it in withCookies }
        val known = profiles.all().first().mapNotNullTo(mutableSetOf()) { it.website }
        for (address in (signedIn - known).values) {
            profiles.save(CookieProfile(id = 0, url = homeOf(address), content = ""))
        }
        signedIn.size
    }

    /**
     * Takes over the logins that somebody has in another browser.
     *
     * @return for how many websites they are, without those whose cookies the browser has refused
     */
    suspend fun add(cookies: List<Cookie>): Int {
        store.add(cookies)
        return remember(cookies.map { it.origin().first })
    }

    /**
     * Signs out of one website and takes it off the list. It stays there as long as it has cookies,
     * because nobody could see them otherwise.
     *
     * @return how many of its cookies are still there because Android could not delete them
     */
    suspend fun remove(website: Website): Int {
        val (own, others) = profiles.all().first().partition { it.website == website.name }
        // Whoever removes the last one does not expect that anything stays behind.
        val isLast = others.all { it.website == null }
        val left = if (isLast) 0.also { store.clear() } else store.remove(website.name)
        if (left == 0) own.forEach { profiles.delete(it) }
        return left
    }

    /** Signs out everywhere. */
    suspend fun removeAll() {
        store.clear()
        profiles.clear()
    }

    /** Where to sign in again, one address for each website. */
    suspend fun addresses(): List<String> =
        profiles.all().first().map { it.url }.byWebsite().values.toList()

    /** Makes a new list out of these [addresses]. The cookies stay as they are. */
    suspend fun replaceWith(addresses: Collection<String>) = remembering.withLock {
        profiles.clear()
        for (address in addresses.byWebsite().values) {
            profiles.save(CookieProfile(id = 0, url = homeOf(address), content = ""))
        }
    }
}

/**
 * What there is to say about the websites on the list, in the order of their names.
 *
 * @param now in milliseconds since 1970
 */
fun describeWebsites(
    profiles: List<CookieProfile>,
    cookies: List<Cookie>,
    now: Long,
): List<Website> {
    val cookiesOf = cookies.filter { it.isValid(now) }.groupBy { websiteOf(it.host) }
    return profiles
        .map { it.url }
        .byWebsite()
        .map { (name, address) ->
            val own = cookiesOf[name].orEmpty()
            Website(
                name = name,
                address = address,
                cookieCount = own.size,
                lastVisit = own.mapNotNull { it.usedAt }.maxOrNull()?.times(1000),
            )
        }
        .sortedBy { it.name }
}

/** The first address of each website, by the name of the website. */
private fun Collection<String>.byWebsite(): Map<String, String> =
    mapNotNull(::findWebAddress).groupBy { websiteOf(hostOf(it)) }.mapValues { it.value.first() }

/** Null if there is no address in it. */
private val CookieProfile.website: String?
    get() = findWebAddress(url)?.let { websiteOf(hostOf(it)) }
