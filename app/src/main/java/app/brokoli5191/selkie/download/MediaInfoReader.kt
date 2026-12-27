package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.util.Format
import app.brokoli5191.selkie.util.VideoInfo
import app.brokoli5191.selkie.util.toHttpsUrl
import java.io.File
import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One medium that yt-dlp is about to download. A post can have several of them.
 *
 * @param position counts from 1
 * @param postTitle the title of the whole post, if yt-dlp gave it one
 */
data class AnnouncedMedia(
    val info: MediaInfo,
    val position: Int = 1,
    val count: Int = 1,
    val postTitle: String? = null,
) {
    /** What describes everything that is downloaded, not only this part of it. */
    val whole: MediaInfo
        get() =
            if (count == 1) info
            else info.copy(title = postTitle ?: info.title, duration = null, streams = emptyList())
}

/** Reads what yt-dlp writes down about a medium right before the download of it begins. */
object MediaInfoReader {
    /**
     * A JSON object per medium, with only what is needed: a full one can have several megabytes.
     */
    const val TEMPLATE =
        """{"info":%(.{id,title,extractor_key,webpage_url,uploader,channel,uploader_id,duration,""" +
            "thumbnail,format_id,ext,vcodec,acodec,width,height,filesize,filesize_approx,tbr})j," +
            """"post":%(.{playlist_title,playlist_autonumber,n_entries})j,""" +
            """"formats":%(requested_formats.:.{format_id,ext,vcodec,acodec,width,height,""" +
            """filesize,filesize_approx,tbr})j}"""

    private val json = Json { ignoreUnknownKeys = true }

    /** Returns the medium in the given line of [file], or null if it is not there yet. */
    fun read(file: File, line: Int): AnnouncedMedia? = runCatching {
        parse(file.readLines()[line - 1])
    }
        .getOrNull()

    fun parse(line: String): AnnouncedMedia {
        val announcement = json.decodeFromString<Announcement>(line)
        return AnnouncedMedia(
            info = announcement.info.toMediaInfo(announcement.formats),
            position = announcement.post.position ?: 1,
            count = announcement.post.count ?: 1,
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
        @SerialName("playlist_title") val title: String? = null,
        @SerialName("playlist_autonumber") val position: Int? = null,
        @SerialName("n_entries") val count: Int? = null,
    )
}

/** @param formats the streams that are downloaded, empty if it is a single one */
fun VideoInfo.toMediaInfo(formats: List<Format> = requestedFormats.orEmpty()): MediaInfo =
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
    )

fun Format.toMediaStream(): MediaStream {
    val isAudio = MediaType.ofFile("." + ext.orEmpty()) == MediaType.Audio
    return MediaStream(
        formatId = formatId.orEmpty(),
        extension = ext.orEmpty(),
        videoCodec = vcodec.toCodec(isThere = !isAudio),
        audioCodec = acodec.toCodec(isThere = true),
        width = width?.toInt(),
        height = height?.toInt(),
        bitrate = tbr?.takeIf { it > 0 },
        size = (fileSize ?: fileSizeApprox)?.toLong()?.takeIf { it > 0 },
    )
}

/** yt-dlp says "none" if there is no such stream, and nothing at all if it does not know. */
private fun String?.toCodec(isThere: Boolean): String? =
    when (this) {
        "none" -> null
        null -> if (isThere) "" else null
        else -> this
    }

private val VideoInfo.ownFormat: Format
    get() =
        Format(
            formatId = formatId,
            ext = ext,
            vcodec = vcodec,
            acodec = acodec,
            width = width,
            height = height,
            tbr = tbr,
            fileSize = fileSize,
            fileSizeApprox = fileSizeApprox,
        )
