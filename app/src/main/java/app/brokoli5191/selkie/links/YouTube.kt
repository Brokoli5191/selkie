package app.brokoli5191.selkie.links

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** YouTube Music is a part of the first one. */
private val YOUTUBE = setOf("youtube.com", "youtu.be", "youtube-nocookie.com", "youtubekids.com")

/** The second one is what the app of Bilibili shares. */
private val BILIBILI = setOf("bilibili.com", "b23.tv")

val String.leadsToYouTube: Boolean
    get() = leadsTo(YOUTUBE)

/** Whether phones get pages there that yt-dlp cannot read. */
val String.hasOtherPagesForPhones: Boolean
    get() = leadsToYouTube || leadsTo(BILIBILI)

private fun String.leadsTo(websites: Set<String>): Boolean {
    val host = toHttpUrlOrNull()?.host ?: return false
    return websites.any { host == it || host.endsWith(".$it") }
}

/** Whether this is a part of a video that somebody has made on YouTube. */
val String.isYouTubeClip: Boolean
    get() = leadsToYouTube && toHttpUrlOrNull()?.pathSegments?.first() == "clip"

/**
 * Whether this leads to a mix and names no video. YouTube makes up such a playlist around a video,
 * and its app shares links to one like those to any other.
 */
val String.isBareMix: Boolean
    get() = videoOfBareMix != null

/** YouTube only has a mix next to its video, and its ID ends with the one of that. */
internal val String.withVideoOfMix: String
    get() {
        val video = videoOfBareMix ?: return this
        val page = toHttpUrlOrNull()?.newBuilder()?.encodedPath("/watch") ?: return this
        return page.setQueryParameter("v", video).build().toString()
    }

private val String.videoOfBareMix: String?
    get() {
        val url = toHttpUrlOrNull()?.takeIf { leadsToYouTube } ?: return null
        if (url.pathSegments.first() != "playlist") return null
        return MIX.matchEntire(url.queryParameter("list").orEmpty())?.groupValues?.get(1)
    }

/** Around a video, around one and for somebody, and around a song on YouTube Music. */
private val MIX = Regex("""RD(?:MM|AMVM)?([\w-]{11})""")
