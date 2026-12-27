package app.brokoli5191.selkie.cookies

/** @param host with a dot in front if the cookie is meant for its subdomains as well */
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
) {
    // The value is as good as a password, so it must not end up in a log by accident.
    override fun toString() = "Cookie($name for $host)"
}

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
