package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.links.forPrograms
import app.brokoli5191.selkie.links.hasOtherPagesForPhones
import app.brokoli5191.selkie.links.isBareMix
import app.brokoli5191.selkie.links.isYouTubeClip
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.Staging
import java.io.File
import kotlinx.serialization.Serializable

/**
 * How Selkie reaches websites. Unlike [DownloadPreferences] this is read when a process starts, so
 * that a corrected proxy or a new login also helps the downloads that are waiting.
 */
data class ConnectionSettings(
    val cookies: File? = null,
    val userAgent: String = "",
    val proxy: String = "",
    val forceIpv4: Boolean = false,
    val useAria2c: Boolean = false,
    val concurrentFragments: Int = 1,
    /** In kilobytes per second, null for no limit. */
    val maxRate: Int? = null,
    /** Remembers what was downloaded, so that yt-dlp skips it the next time. */
    val archive: File? = null,
    val verbose: Boolean = false,
) {
    /**
     * The programs count a "K" as 1024 bytes, and nobody expects that behind "kB". yt-dlp takes 0
     * literally and would wait for ever.
     */
    val bytesPerSecond: Long?
        get() = maxRate?.takeIf { it > 0 }?.let { it * 1000L }
}

/** Hands out the [ConnectionSettings] for one process at a time. */
interface Connections {
    /** The settings, and above all the cookies, must not be used after [block] has returned. */
    suspend fun <T> use(block: suspend (ConnectionSettings) -> T): T
}

/** The place of a task in a playlist. */
@Serializable
data class PlaylistItem(
    val playlistTitle: String,
    /** Counts from 1. */
    val index: Int,
    /** True if the link of the task leads to the playlist and not to the item itself. */
    val isPicked: Boolean,
)

/**
 * What yt-dlp does around a download and can fail at although the video is fine. The next attempt
 * goes without it.
 *
 * @param failure for the log
 * @param names what yt-dlp calls it
 */
enum class OptionalStep(val failure: String, vararg val names: String) {
    /** ffmpeg believes the name of a picture, and some websites call a JPEG a PNG. */
    ConvertCover("Converting the cover has failed", "ThumbnailsConvertor"),
    EmbedCover("Embedding the cover has failed", "EmbedThumbnail"),

    /** Not everything that a website calls subtitles is something that ffmpeg can read. */
    ConvertSubtitles("Converting the subtitles has failed", "SubtitlesConvertor"),
    EmbedSubtitles("Embedding the subtitles has failed", "EmbedSubtitle"),

    /**
     * For ffmpeg, an .m4a file is one for the iPod, and that has no place for Dolby sound. Without
     * this, it becomes an ordinary MP4 file.
     */
    WriteForIpod("Writing for the iPod has failed", "ModifyChapters", "Metadata", "SplitChapters"),
}

/**
 * Translates what the user wants into arguments for yt-dlp.
 *
 * @param certificates the file with the authorities that aria2c shall trust
 * @param decodesAv1 whether the phone plays AV1 without effort
 */
class YtDlpArguments(private val certificates: String, private val decodesAv1: () -> Boolean) {

    /** Asks for everything about a link without downloading it. The answer is one JSON object. */
    fun lookUp(
        url: String,
        preferences: DownloadPreferences,
        connection: ConnectionSettings,
        wholePlaylist: Boolean,
    ): List<String> = buildList {
        this += "--dump-single-json"
        // The entries of a playlist only with their names. Looking up each one could take hours.
        this += "--flat-playlist"
        this += if (wholePlaylist || url.isBareMix) "--yes-playlist" else "--no-playlist"
        addConnection(connection, listOf(url))
        if (preferences.type == MediaType.Audio) this += "--extract-audio"
        addSorting(preferences)
        // Some websites are asked for subtitles only if somebody wants them. The answer is used
        // for the download as well, so they have to be in there. This writes no files.
        this += listOf("--write-subs", "--write-auto-subs")
        if (preferences.subtitles?.translated != true) skipTranslatedSubtitles()
        this += listOf("--", url.forPrograms)
    }

    /**
     * Downloads into the folders of [staging].
     *
     * @param known the answer to an earlier [lookUp] for the same link, which saves asking again
     * @param extractor the name of the only one that may work on the link. yt-dlp takes a page that
     *   it is not made for as one that it does not support.
     * @param postNumber leaves out all videos that belong to other posts
     * @param allowsGaps whether yt-dlp goes on without the fragments of a video that it does not
     *   get, whatever the reason is. Without this it gives up, and the next attempt goes on from
     *   there.
     * @param isLive whether somebody has seen that it is a live stream. That goes on without us, so
     *   nothing waits long for it, and its subtitles only end when it does.
     * @param onlyLive leaves out what is not live any more
     * @param without what has failed in an earlier attempt
     */
    fun download(
        url: String,
        item: PlaylistItem?,
        preferences: DownloadPreferences,
        connection: ConnectionSettings,
        staging: Staging,
        known: File? = null,
        extractor: String? = null,
        postNumber: String? = null,
        allowsGaps: Boolean = false,
        isLive: Boolean = false,
        onlyLive: Boolean = false,
        without: Set<OptionalStep> = emptySet(),
    ): List<String> = buildList {
        this += "--newline"
        this += listOf("--progress-template", "download:${ProgressParser.TEMPLATE}")
        this += "--progress-template"
        this += "postprocess:${ProgressParser.PROCESSING_TEMPLATE}"
        this += listOf("--print-to-file", "before_dl:${MediaInfoReader.TEMPLATE}")
        this += staging.info.path.asLiteral()
        // Files get the time of the download, so galleries show them as new.
        this += "--no-mtime"
        // A post with several videos is one download. The videos of a real playlist are not: this
        // keeps somebody who only shared a link from downloading a whole channel.
        if (item?.isPicked == true) {
            this += listOf("--playlist-items", "${item.index}")
            // One part of a video would get the name of the whole one.
            this += listOf("--concat-playlist", "never")
        } else {
            this += "--flat-playlist"
            this += if (url.isBareMix) "--yes-playlist" else "--no-playlist"
        }
        // The picture of a page with several videos is not one of its media.
        this += "--no-write-playlist-metafiles"
        if (extractor != null) this += listOf("--use-extractors", "$extractor,end")
        val filters =
            listOfNotNull(postNumber?.let { "display_id=$it" }, "is_live".takeIf { onlyLive })
        if (filters.isNotEmpty()) this += listOf("--match-filters", filters.joinToString(" & "))

        addConnection(connection, listOf(url))
        addTransfer(connection, isLive)
        this += listOf("--retry-sleep", "fragment:$PAUSES")
        // The website does not have the fragment, so it shall not take long to find that out.
        if (allowsGaps) this += listOf("--fragment-retries", "5")
        else this += "--abort-on-unavailable-fragments"
        // It can be a live stream that nobody has looked at before.
        val options =
            listOfNotNull(
                "-flush_packets 1",
                // Waits for the picture of an advertisement that has none any more.
                "-max_interleave_delta 1000000".takeIf { preferences.type == MediaType.Audio },
                AS_MP4.takeIf { OptionalStep.WriteForIpod in without },
            )
        this += listOf("--downloader-args", "ffmpeg_o:${options.joinToString(" ")}")
        if (OptionalStep.WriteForIpod in without) {
            OptionalStep.WriteForIpod.names.forEach {
                this += listOf("--postprocessor-args", "$it+ffmpeg_o:$AS_MP4")
            }
        }
        // The archive only knows the IDs of videos. Whoever has a part of one does not have the
        // rest, and whoever has all of it can still want a part.
        val isPart = preferences.clips.isNotEmpty()
        connection.archive
            ?.takeUnless { preferences.incognito || preferences.again || isPart }
            ?.let { this += listOf("--download-archive", it.path) }

        this += listOf("--paths", "home:${staging.media.path}")
        this += listOf("--paths", "temp:${staging.parts.path}")
        this += listOf("--paths", "thumbnail:${staging.images.path}")
        addNames(preferences, item)

        // The chapters of the whole video have wrong times in a part of it. For a clip that was
        // made on YouTube, the last one can even end before it begins, and then ffmpeg gives up.
        val hasChapters = preferences.clips.isEmpty() && !url.isYouTubeClip
        if (preferences.type == MediaType.Audio) addAudio(preferences, item, hasChapters, without)
        else addVideo(preferences, hasChapters, without)
        // yt-dlp begins with them, and the chat of a live stream does not end before the stream.
        if (!isLive) addSubtitles(preferences, without)
        if (preferences.saveThumbnail) {
            this += "--write-thumbnail"
            // The cover of a song is a JPEG already, and there is only one file for both.
            if (!preferences.embedsCover && OptionalStep.ConvertCover !in without) {
                this += listOf("--convert-thumbnails", "png")
            }
        }
        if (preferences.sponsorBlock.isNotEmpty()) {
            this += listOf("--sponsorblock-remove", preferences.sponsorBlock)
        }
        preferences.clips.forEach {
            this += listOf("--download-sections", "*${it.start}-${it.end}")
        }

        // The links in the answer die when they get too old or when the phone changes the network.
        // yt-dlp then asks the website again, but only if it may stop at the first error.
        if (known != null) this += listOf("--abort-on-error", "--load-info-json", known.path)
        else this += listOf("--", url.forPrograms)
    }

    /**
     * Runs a template that the user wrote. Selkie's own settings come first in [config], so the
     * template can overrule each of them.
     *
     * @param results gets the path of every finished file
     * @param again downloads also what an archive knows, also one that the template names
     */
    fun command(
        urls: List<String>,
        config: File,
        results: File,
        again: Boolean = false,
    ): List<String> = buildList {
        this += "--newline"
        this += listOf("--config-locations", config.path)
        if (again) this += "--no-download-archive"
        this += listOf("--print-to-file", "after_move:%(filepath)s", results.path.asLiteral())
        this += "--"
        this += urls.map(String::forPrograms)
    }

    /** The content for the `config` of [command]. */
    fun commandConfig(
        urls: List<String>,
        template: String,
        connection: ConnectionSettings,
        folder: File?,
        restrictFilenames: Boolean,
    ): String {
        val defaults = buildList {
            folder?.let { addAll(listOf("--paths", it.path)) }
            addConnection(connection, urls)
            addTransfer(connection)
            connection.archive?.let { addAll(listOf("--download-archive", it.path)) }
            if (restrictFilenames) this += "--restrict-filenames"
        }
        return defaults.joinToString(" ") { it.quoted() } + "\n" + template.withoutHome() + "\n"
    }

    private fun MutableList<String>.addConnection(
        connection: ConnectionSettings,
        urls: List<String>,
    ) {
        this += listOf("--socket-timeout", "15")
        connection.cookies?.let { this += listOf("--cookies", it.path) }
        // It is the one of a phone.
        val isBetterWithout = urls.isNotEmpty() && urls.all(String::hasOtherPagesForPhones)
        if (connection.userAgent.isNotEmpty() && !isBetterWithout) {
            this += listOf("--add-headers", "User-Agent:${connection.userAgent}")
        }
        if (connection.proxy.isNotEmpty()) this += listOf("--proxy", connection.proxy)
        if (connection.forceIpv4) this += "--force-ipv4"
        if (connection.verbose) this += "--verbose"
    }

    private fun MutableList<String>.addTransfer(
        connection: ConnectionSettings,
        isLive: Boolean = false,
    ) {
        // All attempts would be over in a moment while the phone changes the network.
        this += listOf("--retry-sleep", "http:$PAUSES")
        // ffmpeg does not know the time limit of yt-dlp and would wait for ever. It does not ask
        // again either, so what comes after its limit is missing. A live stream does not wait.
        val seconds = if (isLive) 15 else 60
        this += listOf("--downloader-args", "ffmpeg_i:-rw_timeout ${seconds}000000")
        if (connection.useAria2c) {
            this += listOf("--downloader", "libaria2c.so")
            this += "--downloader-args"
            this += "aria2c:--ca-certificate=$certificates"
        }
        // yt-dlp loads fragments itself, with or without aria2c.
        if (connection.concurrentFragments > 1) {
            this += listOf("--concurrent-fragments", "${connection.concurrentFragments}")
        }
        connection.bytesPerSecond?.let { this += listOf("--limit-rate", "$it") }
    }

    private fun MutableList<String>.addSorting(preferences: DownloadPreferences) {
        val sorter = preferences.formatSorter(decodesAv1())
        if (sorter.isNotEmpty()) this += listOf("--format-sort", sorter)
        val selector = preferences.formatSelector()
        if (selector.isNotEmpty()) this += listOf("--format", selector)
    }

    private fun MutableList<String>.addFormat(preferences: DownloadPreferences) {
        if (preferences.formatId.isEmpty()) {
            addSorting(preferences)
        } else {
            this += listOf("--format", preferences.formatId)
            if (preferences.keepAllAudioTracks) this += "--audio-multistreams"
        }
    }

    private fun MutableList<String>.addVideo(
        preferences: DownloadPreferences,
        hasChapters: Boolean,
        without: Set<OptionalStep>,
    ) {
        addFormat(preferences)
        if (preferences.mergeToMkv) {
            this += listOf("--remux-video", VIDEOS_TO_MKV, "--merge-output-format", "mkv")
        }
        this += listOf("--embed-metadata", "--no-embed-info-json")
        this += if (hasChapters) "--embed-chapters" else "--no-embed-chapters"
        if (preferences.embedThumbnail && OptionalStep.EmbedCover !in without) {
            this += "--embed-thumbnail"
        }
    }

    private fun MutableList<String>.addAudio(
        preferences: DownloadPreferences,
        item: PlaylistItem?,
        hasChapters: Boolean,
        without: Set<OptionalStep>,
    ) {
        addFormat(preferences)
        this += "--extract-audio"
        preferences.conversion.format?.let {
            this += listOf("--audio-format", it)
            this += listOf("--audio-quality", preferences.audioQuality.conversion)
        }
        if (!preferences.embedsCover) return

        this += "--embed-metadata"
        if (OptionalStep.EmbedCover !in without) {
            this += "--embed-thumbnail"
            // A song can have several parts, and each of them has a cover when they are joined.
            this += listOf("--postprocessor-args", "Concat+ffmpeg_o:-disposition:v attached_pic")
        }
        if (!hasChapters) this += "--no-embed-chapters"
        if (OptionalStep.ConvertCover !in without) {
            // Cropping is a part of it, and yt-dlp skips it if there is a JPEG already.
            this += "--convert-thumbnails"
            this += if (preferences.cropArtwork) "jpg>png/jpg" else "jpg"
            if (preferences.cropArtwork) this += listOf("--postprocessor-args", CROP_TO_SQUARE)
        }
        // With an empty default nothing is written if the date is not known, instead of "NA".
        this += listOf("--parse-metadata", "%(release_year,upload_date|)s:%(meta_date)s")
        // A song on its own keeps the album that it has. If one was made up from its title, ten
        // songs would be ten albums.
        if (item == null) return
        this += listOf("--parse-metadata", "%(album,playlist|)s:%(meta_album)s")
        this += listOf("--parse-metadata", "%(track_number,playlist_index)d:%(meta_track)s")
        // Players show the songs as one album only if they also agree on its artist.
        if (item.playlistTitle.isNotEmpty()) {
            val artist = "%(album&|$VARIOUS_ARTISTS)s"
            this += listOf("--parse-metadata", "$artist:%(meta_album_artist)s")
        }
    }

    private fun MutableList<String>.addSubtitles(
        preferences: DownloadPreferences,
        without: Set<OptionalStep>,
    ) {
        val subtitles = preferences.subtitles ?: return
        // Without this, yt-dlp would embed the automatic ones only.
        this += "--write-subs"
        if (subtitles.automatic) this += "--write-auto-subs"
        // Too many requests in a row are refused, and there would be no video either.
        this += listOf("--sleep-subtitles", "1")
        val embeds = subtitles.embed && preferences.type != MediaType.Audio
        if (embeds && OptionalStep.EmbedSubtitles !in without) {
            this += "--embed-subs"
            if (!subtitles.keepFiles) this += listOf("--compat-options", "no-keep-subs")
        }
        if (!subtitles.translated) skipTranslatedSubtitles()
        if (subtitles.languages.isNotEmpty()) this += listOf("--sub-langs", subtitles.languages)
        // Nobody may have seen yet that the stream is live.
        if ("live_chat" !in subtitles.languages) {
            this += listOf("--compat-options", "no-live-chat")
        }
        if (OptionalStep.ConvertSubtitles !in without) {
            subtitles.conversion.format?.let { this += listOf("--convert-subs", it) }
        }
    }

    private fun MutableList<String>.skipTranslatedSubtitles() {
        this += listOf("--extractor-args", "youtube:skip=translated_subs")
    }

    private fun MutableList<String>.addNames(
        preferences: DownloadPreferences,
        item: PlaylistItem?,
    ) {
        if (preferences.restrictFilenames) this += "--restrict-filenames"
        if (preferences.title.isNotEmpty()) {
            this += listOf("--replace-in-metadata", "title", "(?s).+")
            this += preferences.title.replace("\\", "\\\\")
        }
        // The item was asked for by itself, so yt-dlp does not know that it is part of a playlist.
        if (item != null) {
            this += listOf("--parse-metadata", "${item.index}".asField("playlist_index"))
            if (item.playlistTitle.isNotEmpty()) {
                this += listOf("--parse-metadata", item.playlistTitle.asField("playlist"))
            }
        }

        val folder = buildString {
            if (preferences.folderPerWebsite) append("%(extractor_key)s/")
            if (preferences.folderPerPlaylist && !item?.playlistTitle.isNullOrEmpty()) {
                append("%(playlist).200B/")
            }
        }
        val name =
            when {
                preferences.splitByChapter -> {
                    this += "--split-chapters"
                    this += listOf("--output", "chapter:$folder$CHAPTER_NAME")
                    "${OutputTemplate.BASENAME}/${OutputTemplate.TITLE}"
                }

                preferences.clips.isNotEmpty() -> OutputTemplate.CLIP
                else -> preferences.outputTemplate
            }
        this += listOf("--output", folder + name)
    }

    private val DownloadPreferences.embedsCover: Boolean
        get() = type == MediaType.Audio && embedMetadata

    /** For arguments that yt-dlp takes for a template although they are a path. */
    private fun String.asLiteral() = replace("%", "%%")

    /**
     * Sets [field] to this text with `--parse-metadata`. The empty field in front keeps yt-dlp from
     * taking a text such as "Music" for the name of a field.
     */
    private fun String.asField(field: String): String {
        val text = replace('\\', '⧹').asLiteral().replace(":", "\\:")
        return "%(selkie_|)s$text:%($field)s"
    }

    /**
     * Nobody has a home on Android. In most examples for yt-dlp, `~/` stands in front of a folder,
     * and here that would be the one with Python in it, where nobody finds anything again. Without
     * it, the path leads to the folder for commands.
     */
    private fun String.withoutHome() =
        replace(HOME) { if (getOrNull(it.range.last + 1) in ENDS_OF_PATHS) "." else "" }

    /** yt-dlp splits its configuration files like a shell does. */
    private fun String.quoted() = "'" + replace("'", "'\"'\"'") + "'"

    private companion object {
        /** In seconds. They get longer from one attempt to the next, all ten take 40 seconds. */
        const val PAUSES = "linear=1:5"

        /** Only where a path begins. A `~` can also stand in a filter or in a title. */
        val HOME = Regex("""(?<![^\s"'=:])~/+""")
        val ENDS_OF_PATHS = setOf(null, ' ', '\n', '"', '\'')

        const val AS_MP4 = "-f mp4"

        /** The name that players know for an album with songs of several artists. */
        const val VARIOUS_ARTISTS = "Various Artists"

        /** Many players sort by name. The script makes three digits of it if two are too few. */
        const val CHAPTER_NAME =
            OutputTemplate.BASENAME +
                "/%(section_number)02d - %(section_title).200B" +
                OutputTemplate.EXTENSION
        const val CROP_TO_SQUARE =
            "ThumbnailsConvertor+ffmpeg_o:-vf " +
                "crop=\"'if(gt(ih,iw),iw,ih)':'if(gt(iw,ih),ih,iw)'\""

        /**
         * Nothing but videos: a link can lead to music although the user asked for a video, and a
         * file that yt-dlp does not know is often a picture.
         */
        val VIDEOS_TO_MKV = MediaType.Video.extensions.joinToString("/") { "$it>mkv" }
    }
}
