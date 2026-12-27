package app.brokoli5191.selkie.storage

import java.io.File

/**
 * The folder where one task collects its files. Nothing leaves it before it is complete, so the
 * folders of the user never contain half a video. A task that is stopped finds its parts here again
 * when it goes on.
 */
class Staging(val root: File) {
    /** Whatever is not finished yet. */
    val parts = File(root, "parts")

    /** Finished files, in the subfolders they shall have in the end. */
    val media = File(root, "media")

    /** Finished pictures that belong to them. */
    val images = File(root, "images")

    /** What yt-dlp found out about the media, one JSON object per line. */
    val info = File(root, "info.jsonl")

    fun create() {
        listOf(parts, media, images).forEach(File::mkdirs)
        // Keeps gallery apps away from unfinished files.
        File(root, ".nomedia").createNewFile()
    }

    /** For unfinished files that are not what they seem. */
    fun clearParts() {
        parts.deleteRecursively()
        parts.mkdirs()
    }

    fun delete() {
        root.deleteRecursively()
    }
}
