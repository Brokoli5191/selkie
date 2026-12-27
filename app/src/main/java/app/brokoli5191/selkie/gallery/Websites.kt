package app.brokoli5191.selkie.gallery

/** What Selkie knows about single websites with pictures. */
internal object Websites {
    /** The names of yt-dlp for the websites that both programs know. */
    private val NAMES =
        listOf("ArtStation", "BiliBili", "Bluesky", "DeviantArt", "Facebook", "Flickr", "Imgur") +
            listOf("Instagram", "Newgrounds", "Pinterest", "Reddit", "TikTok", "Tumblr") +
            listOf("Twitter", "VK", "Weibo")
    private val BY_CATEGORY = NAMES.associateBy(String::lowercase) + ("directlink" to NOWHERE)

    /** For the address of a file. It says nothing about the website that it is on. */
    const val NOWHERE = "Generic"

    /** @param category the name that gallery-dl has for the website */
    fun nameOf(category: String): String =
        BY_CATEGORY[category] ?: category.replaceFirstChar(Char::uppercaseChar)

    /**
     * The address of a small version of a picture. Without one, a page full of pictures would load
     * all of them in their full size.
     */
    fun previewOf(url: String): String =
        when {
            url.startsWith("https://pbs.twimg.com/media/") ->
                url.replace(TWITTER_SIZE, "name=small")
            url.startsWith("https://i.pinimg.com/originals/") ->
                url.replace("/originals/", "/474x/").substringBeforeLast('.') + ".jpg"
            url.startsWith("https://i.imgur.com/") -> url.replace(IMGUR_FILE, "$1l.$2")
            "artstation.com/p/assets/images/" in url -> url.replace(ARTSTATION_SIZE, "/small/")
            else -> url
        }

    private val TWITTER_SIZE = Regex("name=\\w+")
    private val IMGUR_FILE = Regex("([0-9A-Za-z]{7})\\.(jpe?g|png)$")
    private val ARTSTATION_SIZE = Regex("/(?:8k|4k|large|medium)/(?=[^/]+$)")
}
