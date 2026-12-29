package app.brokoli5191.selkie.download

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Reads what yt-dlp writes. Each website fills in what it likes, so this takes a number for a text
 * and ignores what it cannot use.
 */
internal val YtDlpJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
}

/**
 * One video or song with all formats that the website offers. The answer of yt-dlp has much more
 * than this. Only what Selkie needs is here, because each field can be one that breaks.
 */
@Serializable
data class VideoInfo(
    val id: String = "",
    val title: String = "",
    @SerialName("extractor_key") val extractorKey: String = "",
    @SerialName("webpage_url") val webpageUrl: String? = null,
    @SerialName("original_url") val originalUrl: String? = null,
    val uploader: String? = null,
    @SerialName("uploader_id") val uploaderId: String? = null,
    val channel: String? = null,
    val thumbnail: String? = null,
    val duration: Double? = null,
    @SerialName("is_live") val isLive: Boolean? = null,
    val chapters: List<Chapter>? = null,
    val subtitles: Map<String, List<SubtitleFormat>> = emptyMap(),
    @SerialName("automatic_captions")
    val automaticCaptions: Map<String, List<SubtitleFormat>> = emptyMap(),
    val formats: List<Format>? = null,
    /** What yt-dlp would take: two or more streams, or null if a single one is enough. */
    @SerialName("requested_formats") val requestedFormats: List<Format>? = null,

    // The single one
    @SerialName("format_id") val formatId: String? = null,
    val ext: String = "",
    val vcodec: String? = null,
    val acodec: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val tbr: Double? = null,
    @SerialName("filesize") val fileSize: Double? = null,
    @SerialName("filesize_approx") val fileSizeApprox: Double? = null,
    val format: String? = null,
) {
    /** What yt-dlp takes if nobody picks anything else. Empty if it could not tell. */
    val suggestedFormats: List<Format>
        get() = requestedFormats ?: if (formatId == null) emptyList() else listOf(ownFormat)

    /** Whether there certainly is no picture. Many websites do not say anything about it. */
    val isSoundOnly: Boolean
        get() = formats.orEmpty().ifEmpty { listOf(ownFormat) }.all { it.vcodec == "none" }

    val ownFormat: Format
        get() =
            Format(
                formatId = formatId,
                format = format,
                ext = ext,
                vcodec = vcodec,
                acodec = acodec,
                width = width,
                height = height,
                tbr = tbr,
                fileSize = fileSize,
                fileSizeApprox = fileSizeApprox,
            )
}

@Serializable
data class Format(
    @SerialName("format_id") val formatId: String? = null,
    /** A description, for example `137 - 1920x1080 (1080p)`. */
    val format: String? = null,
    /** Leads to the file itself, for a few hours. */
    val url: String? = null,
    val ext: String? = null,
    val vcodec: String? = null,
    val acodec: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val tbr: Double? = null,
    @SerialName("filesize") val fileSize: Double? = null,
    @SerialName("filesize_approx") val fileSizeApprox: Double? = null,
    val fps: Double? = null,
    /** What else is worth knowing, for example `Premium` or `English original (default), low`. */
    @SerialName("format_note") val note: String? = null,
    /** The language of the sound. */
    val language: String? = null,
    /** 10 for the original language on YouTube, -10 for a description of what can be seen. */
    @SerialName("language_preference") val languagePreference: Double? = null,
) {
    fun isAudioOnly(): Boolean = vcodec == null || vcodec == "none"

    fun isVideoOnly(): Boolean = acodec == null || acodec == "none"

    fun containsVideo(): Boolean = !isAudioOnly()

    fun containsAudio(): Boolean = !isVideoOnly()
}

@Serializable
data class Chapter(
    val title: String? = null,
    @SerialName("start_time") val startTime: Double? = null,
    @SerialName("end_time") val endTime: Double? = null,
)

/** The link is missing if the website delivers the subtitles right away. */
@Serializable
data class SubtitleFormat(
    val ext: String = "",
    val url: String = "",
    val name: String? = null,
    val protocol: String? = null,
)

/** A playlist, a channel, or a post with several videos. */
@Serializable
data class PlaylistResult(
    val title: String? = null,
    val uploader: String? = null,
    val channel: String? = null,
    @SerialName("webpage_url") val webpageUrl: String? = null,
    @SerialName("original_url") val originalUrl: String? = null,
    @SerialName("extractor_key") val extractorKey: String? = null,
    /** Null stands for something that is gone. It still has its place, so it counts. */
    val entries: List<PlaylistEntry?>? = null,
) {
    /**
     * Whether these are the parts of one post, which can be downloaded together. In a playlist
     * every video has a page of its own. And of a page that yt-dlp does not know, nobody can say
     * what the videos on it have to do with each other.
     */
    val isPost: Boolean
        get() = extractorKey != "Generic" && entries.orEmpty().none { it?.type in LISTED }

    /** How many of them are there. In a post, the others are its pictures. */
    val count: Int
        get() = entries.orEmpty().count { it != null }

    /**
     * The same with everything in one list. A channel on YouTube has a list for each of its tabs,
     * such as videos and live streams, and people choose from all of them.
     */
    fun inOneList(): PlaylistResult {
        if (entries.orEmpty().none { it?.type == LIST }) return this
        val all =
            entries.orEmpty().flatMap { if (it?.type == LIST) it.entries.orEmpty() else listOf(it) }
        // Without a page of its own, a video can only be reached by its place in the list.
        val hasPages = all.all { it == null || it.pageUrl != null }
        // The same video can be in several tabs. In a playlist, somebody has put it there twice.
        return if (hasPages) copy(entries = all.distinctBy { it?.pageUrl ?: Any() }) else this
    }
}

private const val LIST = "playlist"

/** The types of entries that lead somewhere else. */
private val LISTED = setOf("url", "url_transparent", LIST)

@Serializable
data class PlaylistEntry(
    /**
     * `url` for a link to a video that was not looked up, `playlist` for a list inside of the list,
     * `video` or null for a complete one.
     */
    @SerialName("_type") val type: String? = null,
    @SerialName("ie_key") val ieKey: String? = null,
    val id: String? = null,
    val url: String? = null,
    val title: String? = null,
    val duration: Double? = null,
    val uploader: String? = null,
    val channel: String? = null,
    val thumbnails: List<Thumbnail>? = null,
    val entries: List<PlaylistEntry?>? = null,
)

@Serializable
data class Thumbnail(
    val url: String = "",
    val height: Double = .0,
    val width: Double = .0,
)
