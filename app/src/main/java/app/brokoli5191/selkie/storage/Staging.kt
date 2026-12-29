package app.brokoli5191.selkie.storage

import java.io.File

/**
 * The folder where one task collects its files. Nothing leaves it before it is complete, so the
 * folders of the user never contain half a video. A task that is stopped finds its parts here again
 * when it goes on.
 *
 * @param shared the folders around it, the inner one first. They go away with the last task.
 */
class Staging(val root: File, private val shared: List<File> = emptyList()) {
    /** Whatever is not finished yet. */
    val parts = File(root, "parts")

    /** Finished files, in the subfolders they shall have in the end. */
    val media = File(root, "media")

    /**
     * What there is of a live stream that has broken off, with a folder for each time, because what
     * comes after that can have the same name. Before it is saved, everything has to be finished.
     */
    val recordings: List<File>
        get() = File(root, "recordings").listFiles().orEmpty().sortedBy { it.name.toInt() }

    /** Finished pictures that belong to them. */
    val images = File(root, "images")

    /** What yt-dlp found out about the media, one JSON object per line. */
    val info = File(root, "info.jsonl")

    /** How much there is of the media so far, in bytes. */
    val size: Long
        get() = (recordings + media + parts).flatMap(File::files).sumOf(File::length)

    private val folders = listOf(parts, media, images)

    fun create() {
        synchronized(Staging) {
            folders.forEach(File::mkdirs)
            // Keeps gallery apps away from unfinished files.
            File(root, ".nomedia").createNewFile()
        }
    }

    /** Another one of the [recordings], which does not exist yet. */
    fun nextRecording(): File {
        val last = recordings.lastOrNull()?.name?.toInt() ?: 0
        return File(root, "recordings/${last + 1}")
    }

    /** For files that are not what they seem, even finished ones. */
    fun clear() {
        folders.forEach(File::deleteRecursively)
        folders.forEach(File::mkdirs)
    }

    /**
     * Lets videos in fragments begin anew. Only the yt-dlp that Selkie starts itself goes on with
     * the right fragment, see `start_yt_dlp.py`.
     */
    fun clearFragments() {
        val files = parts.listFiles().orEmpty()
        for (state in files.filter { it.extension == "ytdl" }) {
            val video = state.path.removeSuffix("ytdl")
            files.filter { it.path.startsWith(video) }.forEach(File::delete)
        }
    }

    /**
     * Lets files begin anew that aria2c has begun. It loads many places of a file at once, and
     * yt-dlp by itself would go on behind the last one, with nothing but zeros in between.
     */
    fun clearAria2c() {
        for (state in parts.walk().filter { it.extension == "aria2" }.toList()) {
            File(state.path.removeSuffix(".aria2")).delete()
            state.delete()
        }
    }

    fun delete() {
        root.deleteRecursively()
        // A folder with something in it stays. But another task can be about to put its own one
        // there.
        synchronized(Staging) { shared.all(File::delete) }
    }

    private companion object
}

/** All files in a folder, also those in its subfolders. */
internal fun File.files(): List<File> =
    walkTopDown().filter(File::isFile).sortedBy(File::getPath).toList()

internal fun File.pathIn(folder: File): String = relativeTo(folder).invariantSeparatorsPath
