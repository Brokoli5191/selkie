package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.links.X_MIRRORS
import app.brokoli5191.selkie.links.forDisplay
import app.brokoli5191.selkie.links.host
import app.brokoli5191.selkie.links.withoutMirror

/**
 * Knows where there are pictures. yt-dlp looks only for videos and music, and of a post with
 * pictures it returns the music or nothing at all.
 */
object PhotoSites {
    /** The link itself says that it leads to pictures, so nobody has to ask yt-dlp first. */
    fun isPhotoLink(url: String): Boolean {
        val address = url.forDisplay
        return PHOTO_LINKS.any { it.matchesAt(address, 0) } || PICTURE_FILE.containsMatchIn(address)
    }

    /** Posts on this website can consist of pictures. */
    fun hasPhotoPosts(url: String): Boolean = url.isOn(PHOTO_HOSTS) || isPin(url)

    /** What is behind this link can have videos and pictures at the same time. */
    fun mixesPicturesAndVideos(url: String): Boolean =
        (url.isOn(MIXED_HOSTS) || isPin(url)) &&
            VIDEO_LINKS.none { it.matchesAt(url.forDisplay, 0) }

    /**
     * gallery-dl finds every video that belongs to a post here. Elsewhere it leaves out those that
     * a post only quotes or shows from another website, and on some it knows only the pictures.
     */
    fun showsEveryVideo(url: String): Boolean =
        url.isOn(setOf("instagram.com", "weibo.com", "weibo.cn"))

    /**
     * The extractor of yt-dlp for the posts on this website. If a post has no video, yt-dlp goes on
     * to the page that its text links to, and that can be anything from a song to a live stream
     * without an end.
     *
     * Null if it does not do that, or if a video from elsewhere is a part of the post.
     */
    fun extractorOfPost(url: String): String? =
        if (url.isOn(X_HOSTS + "bsky.app")) extractorOf(url) else null

    /**
     * What yt-dlp notes with each video of the post behind [url], and with those that it quotes.
     * The text of a post on X can link to another one, which has the same extractor.
     */
    fun numberOfPost(url: String): String? =
        if (url.isOn(X_HOSTS)) POST_ON_X.find(url)?.groupValues?.get(1) else null

    /**
     * Whether the post behind [url] has led yt-dlp to another page.
     *
     * @param extractor what works there
     * @param id the number that it works on, or an empty text if it has not said that
     */
    fun hasLeftPost(url: String, extractor: String, id: String): Boolean {
        val own = extractorOf(url) ?: return false
        // A post can link to another one, and to the Spaces and broadcasts of X, which have
        // extractors of their own.
        if (url.isOn(X_HOSTS)) return extractor != own || "/$id" !in url
        // VK has one for posts and another one for the videos in them.
        return !extractor.startsWith(own, ignoreCase = true)
    }

    private fun extractorOf(url: String): String? =
        EXTRACTORS.entries.firstOrNull { url.isOn(setOf(it.key)) }?.value

    fun isPin(url: String): Boolean = url.isOn(setOf("pin.it")) || PINTEREST.matches(url.host)

    fun isOnTikTok(url: String): Boolean = url.isOn(setOf("tiktok.com", "tiktokv.com"))

    /** Everything that somebody has posted there: a playlist for yt-dlp, a post for gallery-dl. */
    fun isProfileOnTikTok(url: String): Boolean = PROFILE_ON_TIKTOK.matches(url.forDisplay)

    /**
     * On this website, somebody who sees only the music of a post has missed its pictures. A song
     * from elsewhere is just a song.
     */
    fun hasPicturesWithMusic(url: String): Boolean = isOnTikTok(url)

    /**
     * The address under which gallery-dl finds the post behind [url].
     *
     * VK opens posts and pictures above another page, such as `vk.com/somebody?w=wall1_2`.
     * gallery-dl only sees the page behind them and would take all pictures of that person.
     */
    fun addressOfPost(url: String): String =
        url.withoutMirror.replace(BEHIND_A_POST, "$1").replace(ABOVE_A_PAGE, "$1/$2")

    private fun String.isOn(hosts: Set<String>): Boolean {
        val host = host.lowercase()
        return hosts.any { host == it || host.endsWith(".$it") }
    }

    private val X_HOSTS = setOf("x.com", "twitter.com") + X_MIRRORS

    private val MIXED_HOSTS =
        X_HOSTS +
            setOf("instagram.com", "facebook.com", "bsky.app", "tumblr.com") +
            setOf("vk.com", "vk.ru", "weibo.com", "weibo.cn")

    /**
     * What yt-dlp's extractors for a website begin with, if its posts can lead yt-dlp elsewhere: by
     * a link in the text or by a player from another website.
     */
    private val EXTRACTORS =
        X_HOSTS.associateWith { "twitter" } +
            mapOf("bsky.app" to "bluesky", "tumblr.com" to "tumblr") +
            mapOf("vk.com" to "vk", "vk.ru" to "vk")

    // gallery-dl has to know each one of these. Otherwise people would install it for nothing.
    private val PHOTO_HOSTS =
        MIXED_HOSTS +
            setOf("tiktok.com", "tiktokv.com", "reddit.com", "redd.it", "imgur.com") +
            setOf("flickr.com", "flic.kr", "bilibili.com") +
            setOf("newgrounds.com", "vsco.co", "mastodon.social")

    // pinterest.at, at.pinterest.com, pinterest.co.uk
    private val PINTEREST = Regex("""(?:\w+\.)?pinterest\.[a-z]{2,3}(?:\.[a-z]{2})?""")

    /** Any website, as long as the address ends with the name of a picture. */
    private val PICTURE_FILE =
        Regex(
            """^[^/?#]+/[^?#]+\.(?:jpe?g|png|webp|gif|avif|heic|bmp)(?:[?#:].*)?$""",
            RegexOption.IGNORE_CASE,
        )

    private val PROFILE_ON_TIKTOK = Regex("""tiktokv?\.com/@[^/?#]+/?(?:[?#].*)?""")

    private val POST_ON_X = Regex("""/status(?:es)?/(\d+)""")

    // The mirrors take more than X does: a language, the ending of a picture. gallery-dl knows only
    // the number of a picture there.
    private val BEHIND_A_POST =
        Regex(
            """^(https?://(?:\w+\.)?(?:x|twitter)\.com/.+/status/\d+)(?!\d|/(?:photo|video)/).+$""",
        )

    // What lies above a post or an album is a part of it.
    private val ABOVE_A_PAGE =
        Regex(
            """^(https?://(?:\w+\.)?vk\.(?:com|ru))/(?!(?:wall|album)-?\d)[^?#]*""" +
                """\?(?:[^#]*&)?[wz]=([a-z]+-?\d+_\d+).*$""",
        )

    // All of these begin after "https://" and "www."

    /** Where these lead, there is one video and nothing next to it. */
    private val VIDEO_LINKS =
        listOf(
            Regex("""instagram\.com/(?:[^/?#]+/)?(?:reels?|tv)/"""),
            Regex("""(?:\w+\.)?facebook\.com/(?:reel/|watch/?\?|share/[rv]/|[^/?#]+/videos/)"""),
            // The video can lie above another page: vk.com/somebody?z=video1_2
            Regex("""(?:\w+\.)?vk\.(?:com|ru)/(?:[^?#]*\?(?:[^#]*&)?z=)?(?:video|clip)"""),
        )

    private val PHOTO_LINKS =
        listOf(
            Regex("""tiktok\.com/@[^/?#]*/photo/\d"""),
            Regex("""pbs\.twimg\.com/media/"""),
            Regex("""(?:\w+\.)?reddit\.com/gallery/\w"""),
            Regex("""(?:\w+\.)?imgur\.com/(?:a|gallery|album)/\w"""),
            Regex("""(?:\w+\.)?pinterest\.[a-z.]+/(?!pin/|search/|ideas/|_)[^/?#]+/[^/?#]+"""),
            // A video has the same kind of address there, and gallery-dl gets that one too.
            Regex("""(?:\w+\.)?flickr\.com/photos/[^/?#]+/(?:(?:sets|albums)/)?\d"""),
            Regex("""(?:[\w-]+\.)?artstation\.com/(?:artwork|projects)/\w"""),
            Regex("""(?:[\w-]+\.)?deviantart\.com/(?:[^/?#]+/)?art/"""),
            Regex("""pixiv\.net/(?:\w\w/)?artworks/\d"""),
            Regex("""(?:\w+\.)?facebook\.com/(?:photo/?\?|photo\.php\?|[^/?#]+/photos/)"""),
            Regex("""behance\.net/gallery/\d"""),
            Regex("""(?:m\.)?vk\.(?:com|ru)/album-?\d"""),
            Regex("""unsplash\.com/photos/."""),
            Regex("""pexels\.com/(?:\w\w-\w\w/)?photo/."""),
            Regex("""500px\.com/photo/\d"""),
            Regex("""telegra\.ph/."""),
            Regex("""imgchest\.com/p/\w"""),
            Regex("""(?:danbooru\.donmai\.us|e621\.net)/posts/\d"""),
        )
}
