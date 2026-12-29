package app.brokoli5191.selkie.storage

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.documentfile.provider.DocumentFile
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.inChosenLanguage
import java.io.File
import java.io.IOException

/** Why nothing can be saved in a folder. */
enum class FolderProblem {
    /** It is in a cloud or in another app, where yt-dlp cannot go. */
    WithoutPath,
    /** Android wants other types of files there, or none at all. Access to all files helps. */
    NotAllowed,
    /** The same, but only for the subtitles that shall lie next to the files. */
    NoSubtitles,
    /** It is on an SD card. Up to Android 10 that works only through the file picker. */
    OnSdCard,
    /** The SD card is not in the phone. */
    Missing,
    Unwritable,
}

/** Why nothing can be saved in the folder that was chosen for the SD card. */
enum class SdCardProblem {
    /** Android has forgotten that Selkie may use the folder. */
    NotAllowed,
    /** The card or the folder is gone. */
    Missing,
}

/** Finds out which folders Selkie can use. Everything in here takes a moment. */
interface FolderAccess {
    /** The storage of the phone itself. This one is known at once. */
    val phone: Volume

    /** The phone and every card and stick that is there now. */
    fun volumes(): List<Volume>

    /**
     * Null if files can be saved there.
     *
     * @param subtitles the extension of those that shall lie next to the files, null without any
     */
    fun problemOf(folder: File, use: FolderUse, subtitles: String?): FolderProblem?

    /** Null if files can be saved there. */
    fun problemOf(sdCard: Uri): SdCardProblem?

    /** Makes the permission for a folder from the file picker last longer than until a restart. */
    fun keep(tree: Uri)

    fun giveBack(tree: Uri)
}

class DeviceFolderAccess(private val context: Context) : FolderAccess {
    /** Its name changes with the language of the app. */
    override val phone
        get() =
            Volume(
                folder = Environment.getExternalStorageDirectory(),
                name = context.inChosenLanguage().getString(R.string.phone_storage),
                isPhone = true,
            )

    private val hasFullAccess: Boolean
        get() =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    /** Selkie asks for this permission as soon as it is needed. */
    private val mayWrite: Boolean
        get() =
            Build.VERSION.SDK_INT > Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED

    override fun volumes(): List<Volume> {
        val others =
            context.getSystemService<StorageManager>()!!.storageVolumes.filter {
                !it.isPrimary && it.state == Environment.MEDIA_MOUNTED
            }
        return listOf(phone) +
            others.mapNotNull { volume ->
                volume.folder?.let { Volume(it, volume.getDescription(context), isPhone = false) }
            }
    }

    private val StorageVolume.folder: File?
        get() =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) directory
            else uuid?.let { File("/storage", it) }

    override fun problemOf(folder: File, use: FolderUse, subtitles: String?): FolderProblem? {
        val volumes = volumes()
        val sdk = Build.VERSION.SDK_INT
        val hasFullAccess = hasFullAccess
        return when {
            volumes.of(folder) == null -> FolderProblem.Missing
            isClosed(folder, use, volumes, sdk, hasFullAccess) ->
                if (sdk < Build.VERSION_CODES.R) FolderProblem.OnSdCard
                else FolderProblem.NotAllowed
            // It is created together with the first file.
            !mayWrite || !folder.exists() -> null
            !canSave(folder, use.extension) ->
                // Where even commands may save, Android does not mind what somebody saves.
                if (isClosed(folder, FolderUse.Commands, volumes, sdk, hasFullAccess)) {
                    FolderProblem.NotAllowed
                } else {
                    FolderProblem.Unwritable
                }
            subtitles != null && !canSave(folder, subtitles) -> FolderProblem.NoSubtitles
            else -> null
        }
    }

    /** Android decides by the extension. No gallery shows a file that begins with a dot. */
    private fun canSave(folder: File, extension: String): Boolean =
        try {
            File.createTempFile(".selkie", ".$extension", folder).delete()
            true
        } catch (_: IOException) {
            false
        }

    override fun problemOf(sdCard: Uri): SdCardProblem? {
        val volumes = volumes()
        // Nobody can choose the folder again while the card is out. On a new phone, it is not
        // there and was never allowed.
        val isOut = folderOf(sdCard, volumes)?.let { volumes.of(it) == null } == true
        if (isOut) return SdCardProblem.Missing
        val isAllowed =
            context.contentResolver.persistedUriPermissions.any {
                it.uri == sdCard && it.isWritePermission
            }
        return when {
            !isAllowed -> SdCardProblem.NotAllowed
            DocumentFile.fromTreeUri(context, sdCard)?.canWrite() != true -> SdCardProblem.Missing
            else -> null
        }
    }

    override fun keep(tree: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(tree, READ_AND_WRITE)
        } catch (_: SecurityException) {
            // The app behind this folder does not allow that, which shows in problemOf().
        }
    }

    override fun giveBack(tree: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(tree, READ_AND_WRITE)
        } catch (_: SecurityException) {
            // Android has forgotten it already.
        }
    }

    private companion object {
        const val READ_AND_WRITE =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
