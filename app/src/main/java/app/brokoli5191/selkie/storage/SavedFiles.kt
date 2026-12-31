package app.brokoli5191.selkie.storage

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import app.brokoli5191.selkie.media.MediaType
import java.io.File

/** What can be done with finished files. They are either paths or `content:` links. */
class SavedFiles(private val context: Context) {

    fun exists(path: String): Boolean =
        if (path.isLink) document(path)?.exists() == true else File(path).exists()

    /**
     * Whether a file is there that Selkie must not read. Since Android 11, those of an earlier
     * installation belong to nobody.
     */
    fun isClosed(path: String): Boolean = !path.isLink && exists(path) && !File(path).canRead()

    /** In bytes, or 0 if the file does not exist. */
    fun size(path: String): Long =
        if (path.isLink) document(path)?.length() ?: 0 else File(path).length()

    fun typeOf(path: String): MediaType? =
        MediaType.ofFile(if (path.isLink) Uri.decode(path) else path)

    /** The name without the folder, but with the extension. */
    fun nameOf(path: String): String =
        // The last part is the whole path on its volume, such as "1A2B-3C4D:Songs/Lanterns.mp3".
        if (path.isLink)
            path.toUri().lastPathSegment.orEmpty().substringAfter(':').substringAfterLast('/')
        else File(path).name

    /** Where the files are, as people know it, for example "SD card/Songs/Lanterns.mp3". */
    fun placesOf(paths: List<String>): List<String> {
        val volumes = DeviceFolderAccess(context).volumes()
        return paths.map { path ->
            val file = if (path.isLink) fileOf(path.toUri(), volumes) else File(path)
            file?.let { nameOf(it, volumes) } ?: nameOf(path)
        }
    }

    /** @return those that are still there, because Android does not let Selkie delete them */
    fun delete(paths: List<String>): List<String> {
        val (links, files) = paths.partition { it.isLink }
        links.forEach { link -> runCatching { document(link)?.delete() } }
        files.forEach { File(it).delete() }
        // Otherwise the gallery shows them for a while.
        if (files.isNotEmpty()) {
            MediaScannerConnection.scanFile(context, files.toTypedArray(), null, null)
        }
        return paths.filter(::exists)
    }

    /** Opens a file in another app. Returns null if it is not there any more. */
    fun viewIntent(path: String): Intent? {
        val uri = uriOf(path) ?: return null
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeTypeOf(uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Hands files to another app. Returns null if none of them is there any more. */
    fun shareIntent(paths: List<String>): Intent? {
        val uris = paths.mapNotNull(::uriOf)
        val first = uris.firstOrNull() ?: return null
        val types = uris.map(::mimeTypeOf).distinct()
        val intent =
            if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, first)
            else
                Intent(Intent.ACTION_SEND_MULTIPLE)
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        return intent
            .setType(commonTypeOf(types))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Without this, the other app gets no permission for the files.
            .apply {
                clipData =
                    ClipData(null, types.toTypedArray(), ClipData.Item(first)).apply {
                        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                    }
            }
    }

    private fun commonTypeOf(types: List<String>): String {
        val group = types.map { it.substringBefore('/') }.distinct().singleOrNull()
        return types.singleOrNull() ?: if (group == null) "*/*" else "$group/*"
    }

    private fun mimeTypeOf(uri: Uri): String = context.contentResolver.getType(uri) ?: "*/*"

    private fun uriOf(path: String): Uri? =
        when {
            !exists(path) -> null
            path.isLink -> path.toUri()
            else ->
                try {
                    FileProvider.getUriForFile(context, authority(context), File(path))
                } catch (_: IllegalArgumentException) {
                    // A command can save anywhere, also where no other app gets to.
                    null
                }
        }

    private fun document(link: String) = runCatching {
        DocumentFile.fromSingleUri(context, link.toUri())
    }
        .getOrNull()

    private val String.isLink: Boolean
        get() = startsWith("content:")

    companion object {
        /** The provider that lets other apps read a file. */
        fun authority(context: Context) = "${context.packageName}.provider"
    }
}
