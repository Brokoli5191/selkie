package app.brokoli5191.selkie.storage

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where the user wants the files. */
data class Folders(
    val video: File,
    val audio: File,
    val images: File,
    /** For files that no gallery shall show. */
    val hidden: File,
    /**
     * Unfinished files, on the same volume as the folders above, so that moving takes no time. In
     * the folder for [hidden] files is another one with the same name.
     */
    val temporary: File,
    /** A folder that was chosen with the file picker of the system. It replaces the first three. */
    val sdCard: Uri? = null,
) {
    fun of(type: MediaType): File =
        when (type) {
            MediaType.Video -> video
            MediaType.Audio -> audio
            MediaType.Image -> images
        }
}

/** Saves files on the phone and its SD card. */
class DeviceMediaLibrary(private val context: Context, private val folders: () -> Folders) :
    MediaLibrary {
    /** Two tasks that end at the same moment must not choose the same name for their files. */
    private val saving = Mutex()

    override fun staging(taskId: String, hidden: Boolean): Staging =
        stagingIn(File(stagingFolder(hidden), taskId))

    private fun stagingIn(folder: File): Staging {
        val ofAllTasks = folder.parentFile
        return Staging(folder, shared = listOfNotNull(ofAllTasks, ofAllTasks?.parentFile))
    }

    override fun deleteStagingAllBut(taskIds: () -> Set<String>): Long {
        val orphans = stagingAllBut(taskIds)
        val size = orphans.sumOf(::sizeOf)
        orphans.forEach { stagingIn(it).delete() }
        return size
    }

    override fun sizeOfStagingAllBut(taskIds: () -> Set<String>): Long =
        stagingAllBut(taskIds).sumOf(::sizeOf)

    private fun stagingAllBut(taskIds: () -> Set<String>): List<File> {
        val found =
            listOf(false, true)
                .flatMap { hidden -> stagingFolder(hidden).listFiles().orEmpty().asList() }
                .filter(File::isDirectory)
        val known = taskIds()
        return found.filter { it.name !in known }
    }

    private fun sizeOf(folder: File): Long = folder.walk().filter(File::isFile).sumOf(File::length)

    // yt-dlp never lets a name begin with a dot, so no playlist can have this folder as its own.
    private fun stagingFolder(hidden: Boolean): File {
        val folders = folders()
        return if (hidden) File(folders.hidden, folders.temporary.name) else folders.temporary
    }

    override suspend fun publish(
        staging: Staging,
        audioOnly: Boolean,
        hidden: Boolean,
    ): List<String> =
        withContext(Dispatchers.IO) {
            val folders = folders()
            val staged = StagedFile.listOf(staging, audioOnly)
            val saved =
                if (hidden) {
                    saving.withLock { staged.moveTo { folders.hidden } }.map { it.path }
                } else if (folders.sdCard != null) {
                    val copies = saving.withLock {
                        staged.copyTo(DocumentFolder(context, folders.sdCard))
                    }
                    // Up to Android 8, nobody tells the gallery about the new name of a file.
                    val volumes = DeviceFolderAccess(context).volumes()
                    announce(copies.mapNotNull { fileOf(it, volumes) })
                    copies.map(Uri::toString)
                } else {
                    val files = saving.withLock { staged.moveTo { folders.of(it.type) } }
                    announce(files)
                    files.map { it.path }
                }
            val media = saved.filterIndexed { i, _ -> staged[i].isMedium }
            media.ifEmpty { saved }
        }

    override suspend fun announce(files: List<File>) {
        if (files.isEmpty()) return
        withTimeoutOrNull(SCAN_TIMEOUT) {
            suspendCancellableCoroutine { continuation ->
                var left = files.size
                val paths = files.map { it.path }.toTypedArray()
                MediaScannerConnection.scanFile(context, paths, null) { _, _ ->
                    if (synchronized(paths) { --left } == 0) continuation.resume(Unit)
                }
            }
        }
    }

    private fun List<StagedFile>.moveTo(folder: (StagedFile) -> File): List<File> {
        val targets =
            groupBy(folder)
                .flatMap { (target, files) ->
                    val names = freeNames(files.map { it.path }) { File(target, it).exists() }
                    files.zip(names) { staged, name -> staged to File(target, name) }
                }
                .toMap()
        targets.values.mapNotNullTo(mutableSetOf(), File::getParentFile).forEach(::createFolder)
        val moved = mutableListOf<StagedFile>()
        try {
            for ((staged, target) in targets) {
                staged.file.moveTo(target)
                moved += staged
            }
        } catch (e: Exception) {
            for (staged in moved.asReversed()) {
                runCatching { targets.getValue(staged).moveTo(staged.file) }
            }
            throw e
        }
        return map(targets::getValue)
    }

    private fun createFolder(folder: File) {
        // Another task can have created it in this moment, then mkdirs() reports a failure.
        if (!folder.isDirectory && !folder.mkdirs() && !folder.isDirectory) {
            throw IOException("$folder: Permission denied")
        }
    }

    private fun File.moveTo(target: File) {
        // Renaming fails between two volumes, for example if the folder is on an SD card.
        if (renameTo(target)) return
        val folder = target.absoluteFile.parentFile
        folder?.listFiles { file -> file.name.startsWith(UNFINISHED_COPY) }?.forEach(File::delete)
        val copy = File(folder, "$UNFINISHED_COPY.$extension")
        try {
            FileOutputStream(copy).use { output ->
                inputStream().use { it.copyTo(output) }
                output.sync()
            }
            if (target.exists()) throw FileAlreadyExistsException(target)
            if (!copy.renameTo(target)) throw IOException("$target: Permission denied")
        } catch (e: IOException) {
            copy.delete()
            throw e
        }
        delete()
    }

    private fun List<StagedFile>.copyTo(card: DocumentFolder): List<Uri> {
        val names = freeNames(card.possible(map { it.path }), card::contains)
        val copied = mutableListOf<Uri>()
        try {
            for ((staged, name) in zip(names)) copied += card.add(name, staged.file)
        } catch (e: Exception) {
            copied.forEach(card::delete)
            throw e
        }
        return copied
    }

    private companion object {
        val SCAN_TIMEOUT = 10.seconds
    }
}

/**
 * The name of a file in the folder of the user until all of it is there. No gallery shows one that
 * begins with a dot. The extension has to follow, because Android goes by it.
 */
internal const val UNFINISHED_COPY = ".selkie-copy"
