package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import kotlinx.serialization.Serializable

/**
 * What Selkie shows and remembers about a video, a song or a post. It is stored with every task, so
 * it holds only a small part of what yt-dlp knows.
 */
@Serializable
data class MediaInfo(
    /** The ID that the website uses, or one that yt-dlp made up for a website without a name. */
    val id: String = "",
    /** The name that yt-dlp has for the website. "Generic" stands for all that it does not know. */
    val extractor: String = "",
    val title: String = "",
    val uploader: String = "",
    val webpageUrl: String = "",
    val thumbnailUrl: String = "",
    /** In seconds, or null if it is not known. */
    val duration: Int? = null,
    /** The streams that belong to the download. */
    val streams: List<MediaStream> = emptyList(),
    /** The files of a post with pictures. They have no streams. */
    val parts: List<MediaType> = emptyList(),
    /** How many videos or songs yt-dlp has found in one post. */
    val count: Int = 1,
    /** Whoever downloads it gets what is sent from now on, and tomorrow something else. */
    val isLive: Boolean = false,
) {
    /** In bytes, or null if the size of a stream is not known. */
    val size: Long?
        get() = streams.map { it.size ?: return null }.sum().takeIf { it > 0 }

    val isAudioOnly: Boolean
        get() =
            if (parts.isNotEmpty()) parts.all { it == MediaType.Audio }
            else streams.isNotEmpty() && streams.none { it.hasVideo }
}

/** One stream of a download. Video and audio often are separate and get merged afterwards. */
@Serializable
data class MediaStream(
    val formatId: String = "",
    val extension: String = "",
    /** Null if the stream has no picture. */
    val videoCodec: String? = null,
    /** Null if the stream has no sound. */
    val audioCodec: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    /** In kbit/s. */
    val bitrate: Double? = null,
    /** In bytes, often only an estimate. */
    val size: Long? = null,
) {
    /** The shorter side of the picture, the number in front of the p in "1080p". */
    val resolution: Int?
        get() = listOfNotNull(width, height).minOrNull()?.takeIf { hasVideo }

    val hasVideo: Boolean
        get() = videoCodec != null

    val hasAudio: Boolean
        get() = audioCodec != null
}
