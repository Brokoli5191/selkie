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

    /**
     * What the files at [paths] can be called in here. Some cards refuse every name with an emoji,
     * and nobody knows that before somebody tries.
     */
    fun possible(paths: List<String>): List<String> {
        val plain = paths.map(String::withoutEmojis)
        return if (plain == paths || takesEmojis()) paths else plain
    }

    private fun takesEmojis(): Boolean {
        val test = runCatching { create(root, UNKNOWN_TYPE, UNFINISHED_COPY + "\uD83E\uDDAD") }
        test.onSuccess(::delete)
        return test.isSuccess
    }

    /** Copies [file] to [path] and creates the folders on the way. */
    fun add(path: String, file: File): Uri {
        val folder = folderFor(path.substringBeforeLast('/', ""))
        val name = path.substringAfterLast('/')
        val type =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
                ?: UNKNOWN_TYPE
        deleteLeftovers(folder)
        val copy = create(folder, type, "$UNFINISHED_COPY.${file.extension}")
        val canBeRenamed = canBeRenamed(copy)
        if (!canBeRenamed) delete(copy)
        val document = if (canBeRenamed) copy else create(folder, type, name)
        try {
            val output =
                resolver.openOutputStream(document)
                    ?: throw IOException("$document: Permission denied")
            output.use { file.inputStream().use { input -> input.copyTo(it) } }
            return if (canBeRenamed) rename(document, name) else document
        } catch (e: Exception) {
            delete(document)
            throw e
        }
    }

    fun delete(document: Uri) {
        runCatching { DocumentsContract.deleteDocument(resolver, document) }
    }

    /** What is there of a copy if the app has ended in the middle of it. */
    private fun deleteLeftovers(folder: String) {
        val contents = contentsOf(folder)
        val leftovers = contents.filterKeys { it.startsWith(UNFINISHED_COPY) }
        leftovers.values.forEach {
            delete(DocumentsContract.buildDocumentUriUsingTree(tree, it.id))
        }
        contents -= leftovers.keys
    }

    private fun canBeRenamed(document: Uri): Boolean {
        val columns = arrayOf(Document.COLUMN_FLAGS)
        val flags =
            resolver.query(document, columns, null, null, null)?.use { row ->
                if (row.moveToFirst()) row.getInt(0) else 0
            } ?: 0
        return flags and Document.FLAG_SUPPORTS_RENAME != 0
    }

    private fun rename(document: Uri, name: String): Uri =
        try {
            DocumentsContract.renameDocument(resolver, document, name)
        } catch (e: IllegalStateException) {
            throw IOException("$tree: Permission denied", e)
        } ?: throw IOException("$tree: Permission denied")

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

    private companion object {
        const val UNKNOWN_TYPE = "application/octet-stream"
    }
}

/**
 * The same path without the characters that need more than 16 bits, which are nearly all emojis.
 * Other signs, such as hearts, are fine.
 */
internal fun String.withoutEmojis(): String =
    split('/').joinToString("/") { name ->
        val rest = name.replace(EMOJIS, "").trimStart()
        // A name that begins with its extension would be a hidden file.
        if (rest.isEmpty() || rest.startsWith('.') && !name.startsWith('.')) "_$rest" else rest
    }

/** What joins two emojis or gives one its color means nothing without them. */
private val EMOJIS = Regex(""" *[\x{10000}-\x{10FFFF}][\x{10000}-\x{10FFFF}\x{200D}\x{FE0F}]*""")
