package app.brokoli5191.selkie.links

import java.net.IDN

/**
 * This link the way yt-dlp and gallery-dl can use it. What people see, what is compared and what is
 * remembered stays the link that somebody has shared.
 */
val String.forPrograms: String
    get() = withoutMirror.withVideoOfMix.inAscii

/**
 * The same address without anything outside of ASCII, as browsers send it. yt-dlp puts links into
 * headers, and those cannot carry anything else.
 */
private val String.inAscii: String
    get() {
        if (all { it.code < FIRST_OUTSIDE }) return this
        val (scheme, login, host, rest) = PARTS.matchEntire(this)?.destructured ?: return this
        // Names of websites have their own way to write such characters.
        val name = runCatching { IDN.toASCII(host) }.getOrDefault(host)
        return scheme + login.escaped() + name + rest.escaped()
    }

/** What is escaped already stays as it is. */
private fun String.escaped(): String =
    OUTSIDE_OF_ASCII.replace(this) {
        it.value.encodeToByteArray().joinToString("") { byte ->
            "%" + byte.toHexString(HexFormat.UpperCase)
        }
    }

private const val FIRST_OUTSIDE = 128
private val OUTSIDE_OF_ASCII = Regex("""[^\x00-\x7F]+""")
private val PARTS = Regex("""(\w+://)((?:[^/?#]*@)?)([^/?#]*)(.*)""", RegexOption.DOT_MATCHES_ALL)
