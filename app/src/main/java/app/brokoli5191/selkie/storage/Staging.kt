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

    /** Lets everything begin anew that is not finished. */
    fun clearParts() {
        parts.deleteRecursively()
        parts.mkdirs()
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

    /**
     * Deletes the new files that ffmpeg has only begun. It writes them from the beginning the next
     * time, and until then others can use the space.
     */
    fun clearHalfFiles() {
        val files = parts.files()
        for (half in files.filter { it.nameWithoutExtension.endsWith(HALF) }) {
            val name = half.path.substringBeforeLast(HALF)
            // What it is made of. Without that, somebody has given his video such a name.
            val hasSource = files.any {
                it.path.startsWith("$name.") && !it.path.startsWith(name + HALF)
            }
            if (hasSource) half.delete()
        }
    }

    fun delete() {
        root.deleteRecursively()
        // A folder with something in it stays. But another task can be about to put its own one
        // there.
        synchronized(Staging) { shared.all(File::delete) }
    }

    private companion object {
        /** At the end of a name, as yt-dlp has it: "Song.temp.mp4" becomes "Song.mp4". */
        const val HALF = ".temp"
    }
}

/** All files in a folder, also those in its subfolders. */
internal fun File.files(): List<File> =
    walkTopDown().filter(File::isFile).sortedBy(File::getPath).toList()

internal fun File.pathIn(folder: File): String = relativeTo(folder).invariantSeparatorsPath
