package app.brokoli5191.selkie.links

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Websites that lead to the posts of X. People use them in chats, because their links show more of
 * a post there. The rest of the address is the same as on X.
 */
val X_MIRRORS = setOf("fxtwitter.com", "vxtwitter.com", "fixupx.com", "fixvx.com")

/** The address of the same post on X, or this link if it does not lead to a mirror. */
val String.withoutMirror: String
    get() {
        val url = toHttpUrlOrNull() ?: return this
        val isMirror = X_MIRRORS.any { url.host == it || url.host.endsWith(".$it") }
        if (!isMirror) return this
        return url.newBuilder().scheme("https").host("x.com").build().toString()
    }
