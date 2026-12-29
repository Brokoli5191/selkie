package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.PostPart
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
    /** The files of a post with pictures. [streams] knows only what comes from yt-dlp. */
    val parts: List<MediaType> = emptyList(),
    /** How many videos or songs yt-dlp has found in one post. */
    val count: Int = 1,
    /** Whoever downloads it gets what is sent from now on, and tomorrow something else. */
    val isLive: Boolean = false,
    /** It [isLive] although the website does not say so, because there is no end to it. */
    val isEndless: Boolean = false,
) {
    /** In bytes, or null if nobody knows it for all streams and for the pictures next to them. */
    val size: Long?
        get() {
            if (MediaType.Image in parts) return null
            return streams.map { it.size ?: return null }.sum().takeIf { it > 0 }
        }

    val isAudioOnly: Boolean
        get() = if (parts.isNotEmpty()) parts.all { it == MediaType.Audio } else isSound

    /** What yt-dlp brings has no picture. There can still be some next to it. */
    val isSound: Boolean
        get() = streams.isNotEmpty() && streams.none { it.hasVideo }

    /**
     * The same as a post with pictures. yt-dlp may give the address of a video that the post only
     * shows, but all of it is on the page with the pictures.
     *
     * @param images what there is next to the videos that yt-dlp has found
     */
    fun withImages(images: List<PostPart>): MediaInfo {
        if (images.isEmpty()) return this
        val type = if (isSound) MediaType.Audio else MediaType.Video
        return copy(
            webpageUrl = images.map(PostPart::page).distinct().singleOrNull() ?: webpageUrl,
            parts = List(count) { type } + images.map(PostPart::type),
        )
    }

    /** The same if only [clips] of it are wanted, with their share of its size. */
    fun cutTo(clips: List<VideoClip>): MediaInfo {
        val length = duration ?: 0
        if (clips.isEmpty() || length == 0) return this
        val wanted = clips.sumOf(VideoClip::seconds)
        return copy(
            duration = wanted,
            streams =
                streams.map {
                    it.copy(size = it.size?.let { all -> all * wanted / length }, isEstimate = true)
                },
        )
    }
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
    /** In bytes, or null if nobody knows. */
    val size: Long? = null,
    /**
     * Whether [size] only follows from the bitrate, or from the length of a clip. Many websites
     * name the highest bitrate, and then there is a lot less of it in the end.
     */
    val isEstimate: Boolean = false,
) {
    /** The shorter side of the picture, the number in front of the p in "1080p". */
    val resolution: Int?
        get() = listOfNotNull(width, height).minOrNull()?.takeIf { hasVideo }

    val hasVideo: Boolean
        get() = videoCodec != null

    val hasAudio: Boolean
        get() = audioCodec != null
}
