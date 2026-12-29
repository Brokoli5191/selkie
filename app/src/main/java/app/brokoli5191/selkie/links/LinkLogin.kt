package app.brokoli5191.selkie.links

/**
 * The same link or address without a name and a password, for example `socks5://example.com:1080`
 * from `socks5://name:password@example.com:1080`.
 */
fun String.withoutLogin(): String = replace(LOGIN, "://")

private val LOGIN = Regex("""://[^/?#\n]*@""")
