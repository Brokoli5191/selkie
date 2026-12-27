package app.brokoli5191.selkie.storage

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException
import org.robolectric.Robolectric
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject

/** Robolectric still asks the way that DocumentsProvider refuses since Android 8. */
@Implements(DocumentsProvider::class)
class ShadowDocumentsProvider {
    @RealObject private lateinit var provider: DocumentsProvider

    @Implementation
    fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? = provider.query(uri, projection, null as Bundle?, null)
}

/**
 * A folder that the user chose in the file picker, backed by [folder]. An ID is "root" plus the
 * path of the file.
 */
class FakeSdCard : DocumentsProvider() {
    lateinit var folder: File

    /** Runs before a file or folder with the given name is created, and may throw. */
    var beforeCreate: (name: String) -> Unit = {}

    /** Where the content of a file goes, if not into the file itself. */
    var redirect: (File) -> File = { it }

    /** Some apps that offer folders cannot do that. */
    var canRename = true

    /** Runs before a file gets the given name, and may throw. */
    var beforeRename: (name: String) -> Unit = {}

    val tree: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT)

    /** What the file picker gives back for a file. */
    fun newDocument(name: String, content: ByteArray = ByteArray(0)): Uri {
        File(folder, name).writeBytes(content)
        return DocumentsContract.buildDocumentUriUsingTree(tree, "$ROOT/$name")
    }

    fun paths(): Set<String> =
        folder.walk().filter(File::isFile).map { it.relativeTo(folder).path }.toSet()

    private fun fileOf(id: String) = File(folder, id.removePrefix(ROOT))

    private fun idOf(file: File) = ROOT + file.path.removePrefix(folder.path)

    override fun onCreate() = true

    override fun queryRoots(projection: Array<String>?): Cursor = MatrixCursor(emptyArray())

    override fun queryDocument(id: String, projection: Array<String>?): Cursor {
        val file = fileOf(id)
        if (!file.exists()) throw FileNotFoundException("Missing file for $id")
        return cursorOf(listOf(file), projection)
    }

    override fun queryChildDocuments(
        parentId: String,
        projection: Array<String>?,
        sortOrder: String?,
    ): Cursor = cursorOf(fileOf(parentId).listFiles().orEmpty().asList(), projection)

    private fun cursorOf(files: List<File>, projection: Array<String>?): Cursor {
        val cursor = MatrixCursor(projection ?: COLUMNS)
        for (file in files) {
            val row = cursor.newRow()
            row.add(Document.COLUMN_DOCUMENT_ID, idOf(file))
            row.add(Document.COLUMN_DISPLAY_NAME, file.name)
            val type = if (file.isDirectory) Document.MIME_TYPE_DIR else "video/mp4"
            row.add(Document.COLUMN_MIME_TYPE, type)
            row.add(Document.COLUMN_SIZE, file.length())
            row.add(
                Document.COLUMN_FLAGS,
                if (canRename) Document.FLAG_SUPPORTS_RENAME else Document.FLAG_SUPPORTS_WRITE,
            )
        }
        return cursor
    }

    override fun createDocument(parentId: String, mimeType: String, name: String): String {
        beforeCreate(name)
        val file = freeFile(fileOf(parentId), name)
        if (mimeType == Document.MIME_TYPE_DIR) file.mkdir() else file.createNewFile()
        return idOf(file)
    }

    override fun renameDocument(id: String, name: String): String {
        check(canRename) { "Renaming is not supported" }
        beforeRename(name)
        val file = fileOf(id)
        val target = freeFile(file.parentFile!!, name)
        check(file.renameTo(target)) { "Failed to rename to $target" }
        return idOf(target)
    }

    /** Android adds a number too if the name is taken. */
    private fun freeFile(parent: File, name: String): File {
        val wanted = File(name)
        return generateSequence(0) { it + 1 }
            .map {
                if (it == 0) name else "${wanted.nameWithoutExtension} ($it).${wanted.extension}"
            }
            .map { File(parent, it.removeSuffix(".")) }
            .first { !it.exists() }
    }

    override fun deleteDocument(id: String) {
        fileOf(id).deleteRecursively()
    }

    override fun isChildDocument(parentId: String, id: String) = id.startsWith("$parentId/")

    override fun openDocument(
        id: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor =
        ParcelFileDescriptor.open(redirect(fileOf(id)), ParcelFileDescriptor.parseMode(mode))

    companion object {
        private const val AUTHORITY = "app.brokoli5191.selkie.test.sdcard"
        private const val ROOT = "root"
        private val COLUMNS =
            arrayOf(
                Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE,
                Document.COLUMN_FLAGS,
            )

        fun insert(folder: File): FakeSdCard {
            val info =
                ProviderInfo().apply {
                    authority = AUTHORITY
                    exported = true
                    grantUriPermissions = true
                    readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
                    writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
                }
            val card = Robolectric.buildContentProvider(FakeSdCard::class.java).create(info).get()
            card.folder = folder
            return card
        }
    }
}
