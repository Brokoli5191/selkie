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
) {
    // The value is as good as a password, so it must not end up in a log by accident.
    override fun toString() = "Cookie($name for $host)"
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
