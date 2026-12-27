package app.brokoli5191.selkie.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Backups in files that somebody has chosen with the file picker of Android. */
class BackupDocuments(
    private val resolver: ContentResolver,
    private val file: BackupFile = BackupFile(),
) {
    /** @return whether all of it is in the [document] now. If not, the document is deleted. */
    suspend fun write(document: Uri, backup: Backup, password: String?): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val content = file.write(backup, password)
                // The file can be there already, and nothing of it may stay behind the backup.
                val stream =
                    resolver.openOutputStream(document, "wt") ?: throw IOException("No stream")
                stream.use { it.write(content) }
                true
            } catch (e: Exception) {
                // Each app that offers places for files has its own way to fail.
                Log.w(TAG, "Could not save the backup", e)
                delete(document)
                false
            }
        }

    /** The picker creates the document, so it is there even if nothing gets into it. */
    suspend fun delete(document: Uri) {
        withContext(Dispatchers.IO) {
            runCatching { DocumentsContract.deleteDocument(resolver, document) }
                .onFailure { Log.w(TAG, "Could not delete the unfinished backup", it) }
        }
    }

    suspend fun read(document: Uri): BackupContent =
        withContext(Dispatchers.IO) {
            try {
                val stream =
                    resolver.openInputStream(document) ?: throw IOException("There is no stream")
                val content = stream.use { it.readUpTo(BackupFile.MAX_SIZE) }
                if (content == null) BackupContent.Problem.NoBackup else file.read(content)
            } catch (e: Exception) {
                Log.w(TAG, "Could not open the backup", e)
                BackupContent.Problem.Closed
            }
        }

    companion object {
        private const val TAG = "BackupDocuments"

        /** Nobody else knows these files, and with this type Android leaves their name as it is. */
        const val MIME_TYPE = "application/octet-stream"
    }
}
