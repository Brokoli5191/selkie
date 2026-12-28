package app.brokoli5191.selkie.links

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Whether this is a part of a video that somebody has made on YouTube. */
val String.isYouTubeClip: Boolean
    get() {
        val url = toHttpUrlOrNull() ?: return false
        val isYouTube = url.host == "youtube.com" || url.host.endsWith(".youtube.com")
        return isYouTube && url.pathSegments.first() == "clip"
    }
