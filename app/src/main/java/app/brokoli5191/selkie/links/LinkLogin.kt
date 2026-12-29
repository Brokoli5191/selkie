package app.brokoli5191.selkie.links

/**
 * The same link or address without a name and a password, for example `socks5://example.com:1080`
 * from `socks5://name:password@example.com:1080`.
 */
fun String.withoutLogin(): String = replace(LOGIN, "$1")

/** Only at the beginning of a line, because a link can have another one among its parameters. */
private val LOGIN = Regex("""^([\w+.-]+://)[^/?#\n]*@""", RegexOption.MULTILINE)
