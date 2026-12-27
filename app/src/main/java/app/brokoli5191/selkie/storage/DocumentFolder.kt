package app.brokoli5191.selkie.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException

/**
 * A folder that Android lets the app use only through the file picker. Paths are relative to it,
 * with `/` between the parts.
 *
 * An object of this class is for one use only, because it remembers what it has seen.
 */
class DocumentFolder(context: Context, private val tree: Uri) {
    private class Entry(val id: String, val isFolder: Boolean)

    private val resolver = context.contentResolver
    private val root = DocumentsContract.getTreeDocumentId(tree)

    /** By the ID of the folder and the name in lower case. The usual cards ignore the case. */
    private val contents = mutableMapOf<String, MutableMap<String, Entry>>()

    operator fun contains(path: String): Boolean {
        val folders = path.split('/').dropLast(1)
        val folder =
            folders.fold<_, String?>(root) { parent, name ->
                parent?.let { contentsOf(it)[name.lowercase()] }?.takeIf { it.isFolder }?.id
            }
        return folder != null && path.substringAfterLast('/').lowercase() in contentsOf(folder)
    }

    /** Copies [file] to [path] and creates the folders on the way. */
    fun add(path: String, file: File): Uri {
        val folder = folderFor(path.substringBeforeLast('/', ""))
        val type =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
                ?: "application/octet-stream"
        val document = create(folder, type, path.substringAfterLast('/'))
        try {
            val output =
                resolver.openOutputStream(document)
                    ?: throw IOException("$document: Permission denied")
            output.use { file.inputStream().use { input -> input.copyTo(it) } }
        } catch (e: Exception) {
            delete(document)
            throw e
        }
        return document
    }

    fun delete(document: Uri) {
        runCatching { DocumentsContract.deleteDocument(resolver, document) }
    }

    private fun folderFor(path: String): String =
        path.split('/').filter(String::isNotEmpty).fold(root) { parent, name ->
            val siblings = contentsOf(parent)
            val existing = siblings[name.lowercase()]?.takeIf { it.isFolder }
            val folder =
                existing
                    ?: Entry(
                        DocumentsContract.getDocumentId(
                            create(parent, Document.MIME_TYPE_DIR, name),
                        ),
                        isFolder = true,
                    )
            siblings[name.lowercase()] = folder
            folder.id
        }

    private fun create(folder: String, type: String, name: String): Uri =
        try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, folder)
            DocumentsContract.createDocument(resolver, parent, type, name)
        } catch (e: IllegalArgumentException) {
            // That is how some systems say that the card is not there.
            throw IOException("$tree: No such file or directory", e)
        } ?: throw IOException("$tree: Permission denied")

    private fun contentsOf(folder: String): MutableMap<String, Entry> =
        contents.getOrPut(folder) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder)
            val columns =
                arrayOf(
                    Document.COLUMN_DOCUMENT_ID,
                    Document.COLUMN_DISPLAY_NAME,
                    Document.COLUMN_MIME_TYPE,
                )
            val entries = mutableMapOf<String, Entry>()
            // There is no answer if the card was removed. Creating a file then tells why.
            resolver.query(children, columns, null, null, null)?.use { row ->
                while (row.moveToNext()) {
                    val name = row.getString(1) ?: continue
                    val isFolder = row.getString(2) == Document.MIME_TYPE_DIR
                    entries[name.lowercase()] = Entry(row.getString(0), isFolder)
                }
            }
            entries
        }
}
