package app.brokoli5191.selkie.media

import kotlinx.serialization.Serializable

/** What Selkie saves. Every type has a folder of its own. */
@Serializable
enum class MediaType(private val extensions: Set<String>) {
    Video(
        setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "flv", "3gp", "ts", "mpg", "mpeg", "ogv") +
            setOf("wmv", "f4v"),
    ),
    Audio(
        setOf("mp3", "m4a", "opus", "ogg", "oga", "aac", "flac", "wav", "wma", "mka", "weba") +
            setOf("m4b", "alac", "aiff", "ac3", "eac3"),
    ),
    Image(
        setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "heic", "heif", "bmp", "tiff", "jxl"),
    );

    companion object {
        /** Returns null for files that only accompany others, such as subtitles. */
        fun ofFile(name: String): MediaType? {
            val extension = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { extension in it.extensions }
        }
    }
}
