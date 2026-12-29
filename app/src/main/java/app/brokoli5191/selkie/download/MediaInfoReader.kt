package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.net.toHttpsUrl
import java.io.File
import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One medium that yt-dlp is about to download. A post can have several of them.
 *
 * @param position counts from 1
 * @param postId the ID of the whole post, if yt-dlp gave it one
 */
data class AnnouncedMedia(
    val info: MediaInfo,
    val position: Int = 1,
    val count: Int = 1,
    val postId: String? = null,
    val postTitle: String? = null,
) {
    /** What describes everything that is downloaded, not only this part of it. */
    val whole: MediaInfo
        get() =
            if (count == 1) info
            else
                info.copy(
                    id = postId.orEmpty(),
                    title = postTitle ?: info.title,
                    duration = null,
                    streams = emptyList(),
                    count = count,
                )

    /**
     * Whether the website says neither how long nor how large it is. Most links to a file are like
     * that until the server has answered, and some never get an end, see [isEndless].
     */
    val hasOpenEnd: Boolean
        get() {
            val stream = info.streams.singleOrNull() ?: return false
            val type = MediaType.ofFile(".${stream.extension}")
            return count == 1 &&
                (type == MediaType.Audio || type == MediaType.Video) &&
                !info.isLive &&
                info.duration == null &&
                stream.size == null
        }

    /**
     * Whether this goes on until somebody stops it although nobody says that it is live, for
     * example internet radio.
     *
     * @param line shows whether the server knows how much there is of it
     */
    fun isEndless(line: ProgressLine.Transfer): Boolean =
        hasOpenEnd && line.fraction == null && line.formatId == info.streams.single().formatId
}

/** Reads what yt-dlp writes down about a medium right before the download of it begins. */
object MediaInfoReader {
    /**
     * A JSON object per medium, with only what is needed: a full one can have several megabytes.
     */
    const val TEMPLATE =
        """{"info":%(.{id,title,extractor_key,webpage_url,uploader,channel,uploader_id,duration,""" +
            "is_live,thumbnail," +
            "format_id,ext,vcodec,acodec,width,height,filesize,filesize_approx,tbr})j," +
            """"post":%(.{playlist_id,playlist_title,playlist_autonumber,n_entries})j,""" +
            """"formats":%(requested_formats.:.{format_id,ext,vcodec,acodec,width,height,""" +
            """filesize,filesize_approx,tbr})j}"""

    /** Returns the medium in the given line of [file], or null if it is not there yet. */
    fun read(file: File, line: Int): AnnouncedMedia? = runCatching {
        parse(file.readLines()[line - 1])
    }
        .getOrNull()

    fun parse(line: String): AnnouncedMedia {
        val announcement = YtDlpJson.decodeFromString<Announcement>(line)
        return AnnouncedMedia(
            info = announcement.info.toMediaInfo(announcement.formats),
            position = announcement.post.position ?: 1,
            count = announcement.post.count ?: 1,
            postId = announcement.post.id,
            postTitle = announcement.post.title,
        )
    }

    @Serializable
    private class Announcement(
        val info: VideoInfo,
        val post: Post = Post(),
        val formats: List<Format> = emptyList(),
    )

    @Serializable
    private class Post(
        @SerialName("playlist_id") val id: String? = null,
        @SerialName("playlist_title") val title: String? = null,
        @SerialName("playlist_autonumber") val position: Int? = null,
        @SerialName("n_entries") val count: Int? = null,
    )
}

/** @param formats the streams that are downloaded, empty if it is a single one */
fun VideoInfo.toMediaInfo(formats: List<Format> = suggestedFormats): MediaInfo =
    MediaInfo(
        id = id,
        extractor = extractorKey,
        title = title,
        uploader = uploader ?: channel ?: uploaderId.orEmpty(),
        webpageUrl = webpageUrl ?: originalUrl.orEmpty(),
        thumbnailUrl = thumbnail.toHttpsUrl(),
        duration = duration?.roundToInt(),
        streams =
            formats.map(Format::toMediaStream).ifEmpty {
                listOfNotNull(ownFormat.takeIf { formatId != null }?.toMediaStream())
            },
        isLive = isLive == true,
    )

fun Format.toMediaStream(): MediaStream {
    val isAudio = MediaType.ofFile("." + ext.orEmpty()) == MediaType.Audio
    return MediaStream(
        formatId = formatId.orEmpty(),
        extension = ext?.takeIf { it != UNKNOWN_ENDING }.orEmpty(),
        videoCodec = vcodec.toCodec(isThere = !isAudio),
        audioCodec = acodec.toCodec(isThere = true),
        width = width?.toInt(),
        height = height?.toInt(),
        bitrate = tbr?.takeIf { it > 0 },
        size = (fileSize ?: fileSizeApprox)?.toLong()?.takeIf { it > 0 },
        isEstimate = fileSize == null && fileSizeApprox != null,
    )
}

/** yt-dlp says "none" if there is no such stream, and nothing at all if it does not know. */
private fun String?.toCodec(isThere: Boolean): String? =
    when (this) {
        "none" -> null
        null -> if (isThere) "" else null
        else -> this
    }
