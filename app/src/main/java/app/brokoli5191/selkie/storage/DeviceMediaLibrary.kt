package app.brokoli5191.selkie.storage

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where the user wants the files. */
data class Folders(
    val video: File,
    val audio: File,
    val images: File,
    /** For files that no gallery shall show. */
    val hidden: File,
    /** Unfinished files, on the same volume as the folders above, so that moving takes no time. */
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

    override fun staging(taskId: String, hidden: Boolean): Staging =
        Staging(File(stagingFolder(hidden), taskId))

    override fun deleteStagingAllBut(taskIds: Set<String>): Int {
        val orphans =
            listOf(false, true)
                .flatMap { hidden -> stagingFolder(hidden).listFiles().orEmpty().asList() }
                .filter { it.isDirectory && it.name !in taskIds }
        val count = orphans.sumOf { folder -> folder.walkTopDown().count(File::isFile) }
        orphans.forEach { Staging(it).delete() }
        return count
    }

    private fun stagingFolder(hidden: Boolean): File =
        if (hidden) File(folders().hidden, "tmp") else folders().temporary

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
                    staged.moveTo { folders.hidden }.map { it.path }
                } else if (folders.sdCard != null) {
                    staged.copyTo(DocumentFolder(context, folders.sdCard))
                } else {
                    staged.moveTo { folders.of(it.type) }.also { announce(it) }.map { it.path }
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
                    files.map { it to File(target, names.getValue(it.path)) }
                }
                .toMap()
        return map { staged -> targets.getValue(staged).also { staged.file.moveTo(it) } }
    }

    private fun File.moveTo(target: File) {
        val parent = target.parentFile
        if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
            throw IOException("Permission denied: $parent")
        }
        // Renaming fails between two volumes, for example if the folder is on an SD card.
        if (renameTo(target)) return
        try {
            copyTo(target)
        } catch (e: IOException) {
            target.delete()
            throw e
        }
        delete()
    }

    private fun List<StagedFile>.copyTo(card: DocumentFolder): List<String> {
        val copied = mutableListOf<Uri>()
        try {
            forEach { copied += card.add(it.path, it.file) }
        } catch (e: Exception) {
            // All or nothing: the files are still in the staging folder for the next attempt.
            copied.forEach {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, it) }
            }
            throw e
        }
        return copied.map(Uri::toString)
    }

    private companion object {
        val SCAN_TIMEOUT = 10.seconds
    }
}

/** A folder that Android lets the app use only through the file picker. */
class DocumentFolder(private val context: Context, private val tree: Uri) {
    private val resolver = context.contentResolver
    private val folders = mutableMapOf("" to DocumentsContract.getTreeDocumentId(tree))

    /** Copies [file] to [path], which may contain subfolders. The system finds a free name. */
    fun add(path: String, file: File): Uri {
        val folder = folderFor(path.substringBeforeLast('/', ""))
        val type =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
                ?: "application/octet-stream"
        val document = create(folder, type, path.substringAfterLast('/'))
        try {
            val output =
                resolver.openOutputStream(document)
                    ?: throw IOException("Permission denied: $document")
            output.use { file.inputStream().use { input -> input.copyTo(it) } }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, document) }
            throw e
        }
        return document
    }

    private fun folderFor(path: String): String =
        folders.getOrPut(path) {
            val parent = folderFor(path.substringBeforeLast('/', ""))
            val name = path.substringAfterLast('/')
            find(parent, name)
                ?: DocumentsContract.getDocumentId(
                    create(parent, DocumentsContract.Document.MIME_TYPE_DIR, name),
                )
        }

    private fun create(folder: String, type: String, name: String): Uri =
        try {
            DocumentsContract.createDocument(resolver, uriOf(folder), type, name)
        } catch (e: IllegalArgumentException) {
            // That is how some systems say that the card is not there.
            throw IOException("No such file or directory: $tree", e)
        } ?: throw IOException("Permission denied: $tree")

    private fun find(folder: String, name: String): String? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder)
        val columns =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
        return resolver.query(children, columns, null, null, null)?.use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .firstOrNull {
                    it.getString(1) == name &&
                        it.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR
                }
                ?.getString(0)
        }
    }

    private fun uriOf(documentId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
}
