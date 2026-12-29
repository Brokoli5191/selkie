package app.brokoli5191.selkie.cookies

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.Serializable

/** @param host with a dot in front if the cookie is meant for its subdomains as well */
@Serializable
data class Cookie(
    val host: String,
    val name: String,
    val value: String,
    val path: String = "/",
    val isSecure: Boolean = true,
    /** Seconds since 1970, or null if it is valid until the browser is closed. */
    val expiresAt: Long? = null,
    /** When the browser has used it last, in seconds since 1970. Null if nobody knows. */
    val usedAt: Long? = null,
    /** Whether it is hidden from the scripts of the website. */
    val isHttpOnly: Boolean = false,
    /** Null if the website has not said anything about it. */
    val sameSite: SameSite? = null,
    val priority: Priority = Priority.Medium,
    /** Whether the website has other ones where it is embedded in others. */
    val isPartitioned: Boolean = false,
    /** Whether it came without encryption. */
    val isFromHttp: Boolean = false,
) {
    /** Which requests from other websites it goes along with. */
    enum class SameSite {
        None,
        Lax,
        Strict,
    }

    /** Which cookies of a website stay longest if there are too many. */
    enum class Priority {
        Low,
        Medium,
        High,
    }

    /** @param now in milliseconds since 1970 */
    fun isValid(now: Long): Boolean = expiresAt == null || expiresAt > now / 1000

    // The value is as good as a password, so it must not end up in a log by accident.
    override fun toString() = "Cookie($name for $host)"
}

/** What a website would send to set this cookie, with the address it would come from. */
fun Cookie.origin(): Pair<String, String> {
    val site = host.removePrefix(".")
    val scheme = if (isFromHttp && !isSecure) "http" else "https"
    val attributes =
        listOfNotNull(
            "$name=$value",
            "Path=$path",
            if (host.startsWith('.')) "Domain=$site" else null,
            expiresAt?.let { "Expires=${httpDate(it)}" },
            if (isSecure) "Secure" else null,
            if (isHttpOnly) "HttpOnly" else null,
            sameSite?.let { "SameSite=$it" },
            "Priority=$priority",
            if (isPartitioned) "Partitioned" else null,
        )
    return "$scheme://$site" to attributes.joinToString("; ")
}

/** @param time in seconds since 1970 */
private fun httpDate(time: Long): String =
    SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("GMT") }
        .format(Date(time * 1000))

/**
 * What a website would send to get rid of this cookie, each with the address it would come from.
 * Android has no way to delete a single one. But a new cookie with the same host, name and path
 * takes the place of the old one, and if it has expired already, nothing is left.
 */
fun Cookie.deletions(): List<Pair<String, String>> {
    val site = host.removePrefix(".")
    val domain = if (host.startsWith('.')) "; Domain=$site" else ""
    // Without HttpOnly, some names are not allowed.
    val expired =
        "$name=removed; Path=$path$domain; Expires=Thu, 01 Jan 1970 00:00:00 GMT; HttpOnly"
    return if (isSecure) {
        listOf(
            "https://$site" to "$expired; Secure",
            // The one that a website has only for itself, not when it is embedded in others.
            "https://$site" to "$expired; Secure; Partitioned",
        )
    } else {
        // Browsers may tell these apart by where they come from, which nobody knows any more.
        listOf("https://$site" to expired, "http://$site" to expired)
    }
}

/** The file format that yt-dlp and gallery-dl read, once invented by Netscape. */
fun List<Cookie>.toNetscapeFile(): String = buildString {
    append("# Netscape HTTP Cookie File\n")
    append("# Written by Selkie from the cookies of its browser\n")
    for (cookie in this@toNetscapeFile) {
        val fields =
            listOf(
                cookie.host,
                cookie.host.startsWith('.').toString().uppercase(),
                cookie.path,
                cookie.isSecure.toString().uppercase(),
                (cookie.expiresAt ?: 0).coerceAtLeast(0).toString(),
                cookie.name,
                cookie.value,
            )
        // The format has no way to write these. yt-dlp would print the line with the value of the
        // cookie as a warning, and it would end up in the log.
        if (fields.any { SEPARATOR in it }) continue
        append(fields.joinToString("\t")).append('\n')
    }
}

private val SEPARATOR = Regex("[\\t\\r\\n]")

/** The cookies in such a file, whoever has written it. Everything else in it is left out. */
fun cookiesIn(file: String): List<Cookie> = file.lines().mapNotNull(::cookieIn)

private fun cookieIn(line: String): Cookie? {
    // The only comment that means something. yt-dlp knows it as well.
    val isHttpOnly = line.startsWith(HTTP_ONLY)
    val fields = line.removePrefix(HTTP_ONLY).split('\t')
    if (fields.size != 7) return null
    val (host, isForSubdomains, path, isSecure, expiresAt) = fields
    val name = fields[5]
    if (host.startsWith('#') || host.isEmpty() || name.isEmpty() || !path.startsWith('/')) {
        return null
    }
    return Cookie(
        host = if (isForSubdomains.toBoolean()) ".${host.removePrefix(".")}" else host,
        name = name,
        value = fields[6],
        path = path,
        isSecure = isSecure.toBoolean(),
        // Some programs write fractions of a second, and some -1 for a cookie without an end.
        expiresAt = expiresAt.substringBefore('.').toLongOrNull()?.takeIf { it > 0 },
        isHttpOnly = isHttpOnly,
    )
}

private const val HTTP_ONLY = "#HttpOnly_"
