package app.brokoli5191.selkie.storage

import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import java.io.File

/** A part of the storage: the phone itself, an SD card or a USB stick. */
data class Volume(val folder: File, val name: String, val isPhone: Boolean)

/** What is saved in a folder, with the extension of a typical file. */
enum class FolderUse(val extension: String) {
    Videos("mp4"),
    Audio("m4a"),
    Images("jpg"),
    /** Commands work right in their folder, so there are unfinished files of any kind too. */
    Commands("part"),
}

/** The folder behind a link of the file picker, or null if it has no path, as in a cloud. */
fun folderOf(tree: Uri, volumes: List<Volume>): File? = runCatching {
    DocumentsContract.getTreeDocumentId(tree)
}
    .getOrNull()
    ?.let { pathOf(tree.authority, it, volumes) }

/** The file behind a link to it, or null if it has no path. */
fun fileOf(document: Uri, volumes: List<Volume>): File? = runCatching {
    DocumentsContract.getDocumentId(document)
}
    .getOrNull()
    ?.let { pathOf(document.authority, it, volumes) }

/**
 * @param id what the provider [authority] calls the folder, for example `primary:Download/Songs`
 */
fun pathOf(authority: String?, id: String, volumes: List<Volume>): File? {
    val phone = volumes.first { it.isPhone }.folder
    return when (authority) {
        STORAGE_PROVIDER -> {
            val volume = id.substringBefore(':')
            val root =
                when (volume) {
                    "primary" -> phone
                    "home" -> File(phone, "Documents")
                    else ->
                        volumes.map { it.folder }.find { it.name.equals(volume, ignoreCase = true) }
                            ?: File("/storage", volume)
                }
            root.resolve(id.substringAfter(':', ""))
        }

        DOWNLOADS_PROVIDER ->
            when {
                id == "downloads" -> File(phone, "Download")
                id.startsWith("raw:") -> File(id.removePrefix("raw:"))
                else -> null
            }

        else -> null
    }
}

/** The place where the file picker shall open to show [folder]. Null if it cannot show that. */
fun pickerLinkOf(folder: File, volumes: List<Volume>): Uri? {
    val volume = volumes.of(folder) ?: return null
    val root = if (volume.isPhone) "primary" else volume.folder.name
    return DocumentsContract.buildDocumentUri(STORAGE_PROVIDER, "$root:${volume.pathTo(folder)}")
}

/** A folder as people know it, for example "Download/Selkie" or "SD card/Songs". */
fun nameOf(folder: File, volumes: List<Volume>): String {
    // Nobody knows what a card is called that is not in the phone.
    val volume = volumes.of(folder) ?: return folder.path.removePrefix("/storage/")
    val path = volume.pathTo(folder)
    return when {
        path.isEmpty() -> volume.name
        volume.isPhone -> path
        else -> "${volume.name}/$path"
    }
}

/** The same for a link of the file picker, which is always about a card or a cloud. */
fun nameOf(tree: Uri, volumes: List<Volume>): String {
    val folder = folderOf(tree, volumes)?.takeIf { volumes.of(it) != null }
    if (folder != null) return nameOf(folder, volumes)
    // The number of a card that is not in the phone says nothing to anybody.
    val id = tree.lastPathSegment.orEmpty()
    return id.substringAfterLast(':').ifEmpty { id.removeSuffix(":") }
}

/**
 * Whether Android keeps Selkie from saving there, as far as the path and its version tell. For all
 * other folders only a try shows whether they work.
 *
 * Since Android 11 the first folder of a path decides what apps may save in there, on SD cards as
 * well. Access to all files lifts that. Before, everything on the phone was open and everything on
 * SD cards was closed, except through the file picker.
 */
fun isClosed(
    folder: File,
    use: FolderUse,
    volumes: List<Volume>,
    sdk: Int,
    hasFullAccess: Boolean,
): Boolean {
    val volume = volumes.of(folder) ?: return false
    if (sdk < Build.VERSION_CODES.R) return !volume.isPhone
    if (hasFullAccess) return false
    return when (volume.pathTo(folder).substringBefore('/').lowercase()) {
        "download",
        "documents" -> false
        "movies" -> use != FolderUse.Videos
        "dcim",
        "pictures" -> use != FolderUse.Videos && use != FolderUse.Images
        "alarms",
        "audiobooks",
        "music",
        "notifications",
        "podcasts",
        "ringtones" -> use != FolderUse.Audio
        "recordings" -> use != FolderUse.Audio || sdk < Build.VERSION_CODES.S
        // Every app has a place of its own in there.
        "android" -> false
        else -> true
    }
}

fun List<Volume>.of(folder: File): Volume? = find { folder.startsWith(it.folder) }

private fun Volume.pathTo(inside: File): String = inside.toRelativeString(folder)

private const val STORAGE_PROVIDER = "com.android.externalstorage.documents"
private const val DOWNLOADS_PROVIDER = "com.android.providers.downloads.documents"
