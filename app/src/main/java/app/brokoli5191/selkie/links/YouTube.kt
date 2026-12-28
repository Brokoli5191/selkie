package app.brokoli5191.selkie.links

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** YouTube Music is a part of the first one. */
private val YOUTUBE = setOf("youtube.com", "youtu.be", "youtube-nocookie.com", "youtubekids.com")

val String.leadsToYouTube: Boolean
    get() {
        val host = toHttpUrlOrNull()?.host ?: return false
        return YOUTUBE.any { host == it || host.endsWith(".$it") }
    }

/** Whether this is a part of a video that somebody has made on YouTube. */
val String.isYouTubeClip: Boolean
    get() = leadsToYouTube && toHttpUrlOrNull()?.pathSegments?.first() == "clip"
