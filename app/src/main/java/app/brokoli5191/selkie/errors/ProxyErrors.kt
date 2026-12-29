package app.brokoli5191.selkie.errors

/**
 * Finds out from the output of yt-dlp or gallery-dl whether the proxy has turned them away. Then
 * the website is not to blame, and another try ends the same way.
 *
 * What they say depends on the kind of proxy and on who has asked it:
 * - `Tunnel connection failed: 407 Proxy Authentication Required`
 * - `[Errno 255] all offered authentication methods were rejected` for SOCKS
 * - `SOCKS5 authentication failed` from gallery-dl
 * - `HTTP error 407 Proxy Authentication Required` from ffmpeg
 * - `ffmpeg cannot use this proxy` from `start_yt_dlp.py`
 */
object ProxyErrors {
    private val REFUSED =
        Regex(
            listOf(
                    "\\b407 Proxy Authentication Required",
                    "HTTP Error 407\\b",
                    "Tunnel connection failed: 40[0-7]\\b",
                    "all offered (?:SOCKS5 )?authentication methods were rejected",
                    "unknown username or invalid password",
                    "SOCKS5 authentication failed",
                    "No username/password supplied\\. Server requested",
                    "connection not allowed by ruleset",
                    "request rejected because .{0,40}\\bidentd\\b",
                    "ffmpeg cannot use this proxy",
                )
                .joinToString("|"),
            RegexOption.IGNORE_CASE,
        )

    fun areIn(stderr: String): Boolean = REFUSED.containsMatchIn(stderr)
}
