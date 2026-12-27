package app.brokoli5191.selkie.links

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Gives all links to the same thing the same form, so that they can be compared. The result is not
 * made for opening it, and nothing of it is stored, so these rules can change at any time.
 *
 * In doubt two links stay different. It does no harm if somebody is not told that a video is there
 * already, but it does if it is not true.
 */
object UrlNormalizer {
    fun normalize(link: String): String {
        val url = link.toHttpUrlOrNull() ?: return link
        val host = url.host.withoutPrefix()
        val address = host + url.encodedPath.trimEnd('/')
        PAGES.firstNotNullOfOrNull { it.normalize(address, url) }
            ?.let {
                return it
            }
        val normalized =
            url.newBuilder()
                .scheme("https")
                .host(host)
                .encodedPath("/")
                .query(null)
                .fragment(url.fragment?.takeIf(PAGE_IN_FRAGMENT::containsMatchIn))
        url.pathSegments.dropLastWhile(String::isEmpty).forEach(normalized::addPathSegment)
        (0 until url.querySize)
            .filterNot { saysNothing(url.queryParameterName(it), host) }
            .sortedBy(url::queryParameterName)
            .forEach {
                normalized.addQueryParameter(
                    url.queryParameterName(it),
                    url.queryParameterValue(it),
                )
            }
        return normalized.toString()
    }

    /** The websites for phones have the same pages as the ones for computers. */
    private fun String.withoutPrefix(): String {
        val host = removePrefix("www.")
        val name = MOBILE.firstOrNull(host::startsWith)?.let(host::removePrefix)
        // There is a website that is called mobile.de.
        val short = name?.takeIf { '.' in it } ?: host
        return SAME_HOSTS[short] ?: short
    }

    private fun saysNothing(parameter: String, host: String): Boolean =
        parameter.isEmpty() ||
            parameter.startsWith("utm_") ||
            parameter in TRACKING ||
            TRACKING_ON.any { (website, names) ->
                (host == website || host.endsWith(".$website")) && parameter in names
            }

    private val MOBILE = listOf("m.", "mobile.")

    /**
     * Mostly the fragment leads to a place on the page or to a time in the video. But some websites
     * have the name of the page itself in there.
     */
    private val PAGE_IN_FRAGMENT = Regex("""^(?:[/!]|(?!t=)\w+=)""")

    /** Other names of the same website, and some that show the posts of X in a nicer way. */
    private val SAME_HOSTS =
        mapOf(
            "twitter.com" to "x.com",
            "fxtwitter.com" to "x.com",
            "vxtwitter.com" to "x.com",
            "fixupx.com" to "x.com",
            "fixvx.com" to "x.com",
            "threads.net" to "threads.com",
            "instagr.am" to "instagram.com",
        )

    /** They only tell the website who has shared a link and where somebody has found it. */
    private val TRACKING =
        setOf("fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "ttclid", "twclid") +
            setOf("yclid", "igsh", "igshid", "mibextid", "mc_cid", "mc_eid", "srsltid") +
            setOf("is_from_webapp", "sender_device", "_ga", "_gl")

    /** The same for names that can mean something else on another website. */
    private val TRACKING_ON =
        mapOf(
            "youtube.com" to setOf("si", "feature", "pp", "ab_channel", "app"),
            "youtu.be" to setOf("si", "feature"),
            "x.com" to setOf("s", "t", "ref_src", "ref_url", "cxt"),
            "tiktok.com" to setOf("_r", "_t", "web_id"),
            "facebook.com" to setOf("rdid", "share_url", "_rdr", "__tn__", "locale"),
            "soundcloud.com" to setOf("si", "in", "ref"),
        )

    /**
     * Pages that show one certain thing, so that nothing else in their links matters.
     *
     * @param pattern the host and the path, with the ID as its only group
     * @param normalized what stands in front of the ID in the form that all of them get
     * @param parameter where the ID is if it does not stand in the path
     */
    private class Page(
        pattern: String,
        private val normalized: String,
        private val parameter: String? = null,
    ) {
        private val pattern = Regex(pattern)

        /** Null if this is another page. */
        fun normalize(address: String, url: HttpUrl): String? {
            val match = pattern.matchEntire(address) ?: return null
            val id = if (parameter == null) match.groupValues[1] else url.queryParameter(parameter)
            return if (id.isNullOrEmpty()) null else "https://$normalized$id"
        }
    }

    private const val YOUTUBE = """(?:[\w-]+\.)?youtube(?:-nocookie|kids)?\.com"""
    private const val FACEBOOK = """(?:[\w-]+\.)?facebook\.com"""
    private const val PINTEREST = """(?:[\w-]+\.)?pinterest\.[a-z]{2,3}(?:\.[a-z]{2})?"""

    private val PAGES =
        listOf(
            Page("$YOUTUBE/watch", "youtube.com/watch?v=", parameter = "v"),
            Page("""youtu\.be/([\w-]{11})""", "youtube.com/watch?v="),
            Page(
                // The two exceptions are as long as an ID, but lead to playlists and channels.
                """$YOUTUBE/(?:shorts|live|embed|v|e)/(?!videoseries|live_stream)([\w-]{11})""",
                "youtube.com/watch?v=",
            ),
            Page("$YOUTUBE/playlist", "youtube.com/playlist?list=", parameter = "list"),
            // yt-dlp takes the number at the end for a choice among the videos of a post.
            Page(
                """x\.com/(?:(?:[^/]+|i/web)/)?status(?:es)?/(\d+(?:/(?:photo|video)/\d+)?)""",
                "x.com/i/status/",
            ),
            Page(
                """(?:[\w-]+\.)?tiktokv?\.com/(?:(?:@[^/]*|share)/(?:video|photo)|v|embed(?:/v2)?|""" +
                    """player/v1)/(\d+)(?:\.html)?""",
                "tiktok.com/@/video/",
            ),
            // The links that Instagram makes for sharing have other codes.
            Page(
                """instagram\.com/(?:(?!share/)[^/]+/)?(?:p|tv|reels?)/([\w-]+)""",
                "instagram.com/p/",
            ),
            Page(
                """$FACEBOOK/(?:watch(?:/live)?|video(?:/video)?\.php)""",
                "facebook.com/watch?v=",
                parameter = "v",
            ),
            Page(
                """$FACEBOOK/(?:[^/]+/videos/(?:[^/]+/)?|reel/)(\d+)""",
                "facebook.com/watch?v=",
            ),
            Page(
                """(?:[\w-]+\.)?reddit\.com/(?:(?:r|u|user)/[^/]+/)?(?:comments|gallery)/(\w+)(?:/.*)?""",
                "reddit.com/comments/",
            ),
            Page("""redd\.it/(\w+)""", "reddit.com/comments/"),
            Page("""$PINTEREST/pin/(?:[^/]*--)?(\d+)""", "pinterest.com/pin/"),
            Page("""threads\.com/(?:@[^/]+/post|t)/([\w-]+)""", "threads.com/t/"),
            Page(
                """(?:[\w-]+\.)?tumblr\.com/(?:blog/view/)?[^/]+/(\d+)(?:/.*)?""",
                "tumblr.com/post/",
            ),
            // The code behind the number opens a video that is not listed.
            Page(
                """vimeo\.com/(?:(?:channels|groups|album|showcase)/[^/]+/(?:videos?/)?)?""" +
                    """(\d+)(?:/[0-9a-f]+)?""",
                "vimeo.com/",
            ),
            Page("""player\.vimeo\.com/video/(\d+)""", "vimeo.com/"),
            Page(
                """dailymotion\.com/(?:embed/)?video/([0-9a-zA-Z]+)(?:_[^/]*)?""",
                "dailymotion.com/video/",
            ),
            Page("""dai\.ly/([0-9a-zA-Z]+)""", "dailymotion.com/video/"),
            Page("""twitch\.tv/(?:videos|[^/]+/v(?:ideo)?)/(\d+)""", "twitch.tv/videos/"),
            Page(
                """(?:clips\.twitch\.tv/(?!embed$)|twitch\.tv/(?:[^/]+/)?clip/)([\w-]+)""",
                "clips.twitch.tv/",
            ),
            // Its links have a key in them that is another one each time.
            Page(
                """xiaohongshu\.com/(?:explore|discovery/item)/([0-9a-f]+)""",
                "xiaohongshu.com/explore/",
            ),
        )
}
