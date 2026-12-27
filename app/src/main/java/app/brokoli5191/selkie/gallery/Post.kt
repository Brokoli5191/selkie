package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.media.MediaType
import kotlinx.serialization.Serializable

/** Something on the internet that consists of several files, above all pictures. */
data class Post(
    /** The name that yt-dlp has for the website, so that the history knows both by the same. */
    val website: String,
    val id: String,
    val title: String,
    val author: String,
    val url: String,
    val parts: List<PostPart>,
    /** There are more parts than Selkie has asked for. */
    val isCut: Boolean = false,
) {
    fun count(type: MediaType): Int = parts.count { it.type == type }

    /** @param chosen the parts that are downloaded */
    fun toMediaInfo(chosen: List<PostPart> = parts): MediaInfo =
        MediaInfo(
            id = id,
            extractor = website,
            title = title,
            uploader = author,
            webpageUrl = url,
            thumbnailUrl = chosen.firstOrNull { it.previewUrl.isNotEmpty() }?.previewUrl.orEmpty(),
            duration = chosen.singleOrNull()?.duration,
            parts = chosen.map(PostPart::type),
        )
}

/** A picture, a video or a sound in a [Post]. */
@Serializable
data class PostPart(
    val type: MediaType,
    /** The page that it is on. A link can lead to several of them. */
    val page: String,
    /** Its place among everything on that page, counted from 1. */
    val number: Int,
    /** Its place among the parts of the same type, counted from 1. */
    val position: Int,
    /** How many parts of the same type there are. */
    val siblings: Int,
    /** A small version of the picture, empty if there is none. */
    val previewUrl: String = "",
    val width: Int? = null,
    val height: Int? = null,
    /** In seconds. */
    val duration: Int? = null,
    /** In bytes. */
    val size: Long? = null,
)
