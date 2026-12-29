package app.brokoli5191.selkie.links

import app.brokoli5191.selkie.cookies.hostOf
import app.brokoli5191.selkie.cookies.websiteOf

/**
 * The website that a link leads to, with one name for all of its addresses: `youtube.com` also
 * stands for youtu.be and music.youtube.com. Null if this is no link.
 */
fun websiteBehind(link: String): String? {
    if (link.leadsToYouTube) return "youtube.com"
    val host =
        hostOf(link).ifEmpty {
            return null
        }
    val known = OTHER_ADDRESSES.entries.find { (it) -> host == it || host.endsWith(".$it") }
    if (known != null) return known.value
    // This reads a file. If that is not possible, the host is good enough.
    return runCatching { websiteOf(host) }.getOrDefault(host)
}

private val OTHER_ADDRESSES =
    UrlNormalizer.SAME_HOSTS +
        mapOf(
            "b23.tv" to "bilibili.com",
            "dai.ly" to "dailymotion.com",
            "fb.watch" to "facebook.com",
            "flic.kr" to "flickr.com",
            "pin.it" to "pinterest.com",
            "redd.it" to "reddit.com",
            "weibo.cn" to "weibo.com",
        )
