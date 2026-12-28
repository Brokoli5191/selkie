package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.extensionByContent
import app.brokoli5191.selkie.storage.Staging
import java.io.File

/** yt-dlp's ending for a file if neither the link nor the website says what it is. */
internal const val UNKNOWN_ENDING = "unknown_video"

/**
 * Gives such a file the ending that fits its content, as if yt-dlp had finished it. yt-dlp itself
 * fails after the download, because ffmpeg does not know that ending.
 *
 * @return the ending, or null if there is no such file or if it is nothing that Selkie saves
 */
internal fun Staging.finishUnknownFile(): String? {
    val file = parts.walk().filter { it.extension == UNKNOWN_ENDING }.singleOrNull() ?: return null
    val extension = file.extensionByContent() ?: return null
    val finished = File(media, file.relativeTo(parts).path.removeSuffix(UNKNOWN_ENDING) + extension)
    finished.parentFile?.mkdirs()
    return extension.takeIf { file.renameTo(finished) }
}
