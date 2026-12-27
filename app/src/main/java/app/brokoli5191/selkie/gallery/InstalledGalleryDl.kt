package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.storage.writeAtomically
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The gallery-dl that was fetched from PyPI, or its absence.
 *
 * Every installation has a folder of its own, and a small file names the one in use. An update so
 * never touches what a running process reads from, and there is a complete gallery-dl or none.
 */
class InstalledGalleryDl(private val root: File) {
    private val pointer = File(root, "current")
    private val folders = File(root, "versions")

    /** Belongs to gallery-dl alone, which keeps the sessions of websites in there. */
    val home = File(root, "home")

    private val lock = Any()
    private val users = mutableMapOf<File, Int>()
    private var current: File? = findCurrent()
    private val mutableVersion = MutableStateFlow(current?.let(::versionIn))

    /** Null if gallery-dl is not installed. */
    val version: StateFlow<String?> = mutableVersion.asStateFlow()

    /** The packages of the installation in use. */
    val packages: List<InstalledPackage>
        get() = synchronized(lock) { current }?.let(::packagesIn).orEmpty()

    /**
     * Lends the folder with the packages. It stays as it is until [block] has returned, whatever
     * happens to the installation in the meantime.
     *
     * @throws GalleryDlMissingException if there is none
     */
    suspend fun <T> use(block: suspend (packages: File) -> T): T {
        val folder =
            synchronized(lock) {
                (current ?: throw GalleryDlMissingException()).also(::protect)
            }
        try {
            return block(folder)
        } finally {
            release(folder)
        }
    }

    /**
     * Puts another version in the place of the one in use, or leaves everything as it is if [fill]
     * fails.
     *
     * @param packages what [fill] puts into the empty folder that it gets
     */
    suspend fun replace(packages: List<InstalledPackage>, fill: suspend (File) -> Unit) {
        val version = packages.first { it.name == GALLERY_DL }.version
        val folder = synchronized(lock) { newFolder(version).also(::protect) }
        try {
            fill(folder)
            File(folder, LIST).writeAtomically(json.encodeToString(packages))
            synchronized(lock) {
                pointer.writeAtomically(folder.name)
                current = folder
            }
            mutableVersion.value = version
        } finally {
            release(folder)
        }
    }

    private fun newFolder(version: String): File {
        val folder =
            generateSequence(1) { it + 1 }
                .map { File(folders, "$version-$it") }
                .first { !it.exists() }
        if (!folder.mkdirs()) throw IOException("Could not create $folder")
        return folder
    }

    /** Keeps [deleteLeftovers] away from a folder. */
    private fun protect(folder: File) {
        users[folder] = (users[folder] ?: 0) + 1
    }

    private fun release(folder: File) {
        synchronized(lock) {
            val left = users.getValue(folder) - 1
            if (left > 0) users[folder] = left else users -= folder
        }
        deleteLeftovers()
    }

    fun remove() {
        synchronized(lock) {
            // Without this file, whatever cannot be deleted now is only a leftover.
            if (pointer.exists() && !pointer.delete()) {
                throw IOException("Could not delete $pointer")
            }
            current = null
        }
        mutableVersion.value = null
        deleteLeftovers()
        home.deleteRecursively()
    }

    /** Deletes the installations that are neither the current one nor needed at the moment. */
    fun deleteLeftovers() {
        synchronized(lock) {
            folders
                .listFiles()
                .orEmpty()
                .filter { it != current && it !in users }
                .forEach(File::deleteRecursively)
        }
    }

    private fun findCurrent(): File? {
        val name = runCatching { pointer.readText().trim() }.getOrDefault("")
        return File(folders, name).takeIf { name.isNotEmpty() && versionIn(it) != null }
    }

    private fun versionIn(folder: File): String? =
        packagesIn(folder).firstOrNull { it.name == GALLERY_DL }?.version

    private fun packagesIn(folder: File): List<InstalledPackage> = runCatching {
        json.decodeFromString<List<InstalledPackage>>(File(folder, LIST).readText())
    }
        .getOrDefault(emptyList())

    companion object {
        const val GALLERY_DL = "gallery-dl"
        private const val LIST = "packages.json"
        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable data class InstalledPackage(val name: String, val version: String, val sha256: String)

/** Pictures were asked for, but the component for them is not there. */
class GalleryDlMissingException : IOException("gallery-dl is not installed")
