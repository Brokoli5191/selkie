package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.download.ConnectionSettings
import app.brokoli5191.selkie.links.forPrograms
import java.io.File
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Translates what the user wants into arguments for gallery-dl.
 *
 * @param cache where it remembers the sessions of websites
 */
class GalleryDlArguments(ffmpeg: String, private val cache: File) {
    /**
     * For yt-dlp, which gallery-dl uses for videos in fragments. By itself, yt-dlp leaves out a
     * fragment as soon as the website refuses it once, and nobody hears of it.
     */
    private val ytDlpOptions = buildJsonObject {
        put("ffmpeg_location", ffmpeg)
        put("skip_unavailable_fragments", false)
        put("retries", RETRIES)
        put("fragment_retries", RETRIES)
        putJsonObject("retry_sleep_functions") {
            put("http", PAUSE)
            put("fragment", PAUSE)
        }
    }

    /** Asks for everything there is behind a link. [PostReader] understands the answer. */
    fun lookUp(url: String, connection: ConnectionSettings): List<String> = buildList {
        addCommon(connection)
        // Short links lead to another page, which is asked as well.
        this += "--resolve-json"
        this += listOf("--range", "1-$MAX_PARTS")
        this += listOf("--", url.forPrograms)
    }

    /**
     * Downloads some parts of a post. [PostEvents] reads what happens to them.
     *
     * @param page the address that [PostReader] found for these parts. The numbers of the parts
     *   begin anew for each page.
     * @param numbers counts from 1 through all parts of the page
     */
    fun download(
        page: String,
        numbers: List<Int>,
        folder: File,
        connection: ConnectionSettings,
    ): List<String> = buildList {
        // Without a valid range, gallery-dl would download everything.
        require(numbers.isNotEmpty())
        addCommon(connection)
        this += listOf("--range", numbers.joinToString(","))
        this += listOf("--directory", folder.path)
        this += listOf("--filename", PostEvents.FILE_NAME)
        // Two pictures of a post can have the same name.
        this += listOf("--option", "skip=enumerate")
        // Files get the time of the download, so galleries show them as new.
        this += "--no-mtime"
        // In KiB per second.
        connection.maxRate?.takeIf { it > 0 }?.let { this += listOf("--limit-rate", "${it}k") }
        this += listOf("--option", "downloader.ytdl.raw-options=$ytDlpOptions")
        // After a second attempt in the same process, a fragment could be missing: yt-dlp counts
        // wrong when it goes on. PartDownloader repeats these videos instead.
        this += listOf("--option", "downloader.ytdl.retries=0")
        addAll(PostEvents.arguments)
        this += listOf("--", page)
    }

    /** Both use the same ones, so that the parts have the same order each time. */
    private fun MutableList<String>.addCommon(connection: ConnectionSettings) {
        // Nobody can answer questions, and other apps could leave a configuration somewhere.
        this += listOf("--config-ignore", "--no-input", "--no-colors")
        this += listOf("--http-timeout", "15", "--sleep-retries", "1")
        // As "--retries", it would count more than what is said about yt-dlp.
        this += listOf("--option", "extractor.retries=3")
        // It would wait for a minute each time, and longer than a quarter of an hour on Twitter.
        this += listOf("--sleep-429", "5", "--option", "extractor.twitter.ratelimit=abort")
        this += listOf("--cache-file", cache.path)
        if (connection.cookies != null) {
            // It would write its own cookies into the file otherwise.
            this += listOf("--cookies", connection.cookies.path, "--option", "cookies-update=false")
            // The other interface of Reddit does not know who is logged in.
            this += listOf("--option", "extractor.reddit.api=rest")
        }
        if (connection.userAgent.isNotEmpty()) {
            this += listOf("--user-agent", connection.userAgent)
        }
        if (connection.proxy.isNotEmpty()) this += listOf("--proxy", connection.proxy)
        if (connection.forceIpv4) this += "--force-ipv4"
        if (connection.verbose) this += "--verbose"
        // One file with picture and sound instead of a list of streams.
        this += listOf("--option", "extractor.instagram.videos=merged")
        // Every part then tells on which page it is.
        this += listOf("--option", "metadata-extractor=_extr", "--option", "keywords-eval=true")
        this += listOf("--option", "keywords={\"${PostReader.PAGE}\":\"\\fE _extr.url\"}")
    }

    companion object {
        /** Whoever wants more than that does not choose single pictures any more. */
        const val MAX_PARTS = 300

        private const val RETRIES = 10

        /**
         * In seconds. All of them take half a minute, enough to change from Wi-Fi to mobile data.
         */
        private const val PAUSE = 3
    }
}
