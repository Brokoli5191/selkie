package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.engine.DoesNotStartException
import app.brokoli5191.selkie.net.download
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient

/**
 * Fetches gallery-dl and what it needs from PyPI. Selkie does not come with it: the two are
 * separate programs with licenses that do not mix.
 *
 * @param folder for the packages on their way
 */
class GalleryDlInstaller(
    private val http: OkHttpClient,
    private val pyPi: PyPi,
    private val installed: InstalledGalleryDl,
    private val python: Python,
    private val folder: File,
) {
    /** What the installer needs from the programs that came with the app. */
    interface Python {
        suspend fun version(): PackageVersion

        /** Translates the packages in advance, which takes a second from every later start. */
        suspend fun compile(packages: File)

        /** Finds out whether the gallery-dl in this folder works on this device. */
        suspend fun starts(packages: File): Boolean
    }

    private val mutex = Mutex()

    /**
     * Installs the newest version, or replaces an older one with it. Whoever calls while this is
     * running waits for that one.
     *
     * @return false if everything is up to date
     * @throws IOException if it fails. What was there before stays as it is.
     */
    suspend fun install(): Boolean = mutex.withLock {
        try {
            val wheels =
                pyPi.resolve(listOf(InstalledGalleryDl.GALLERY_DL, SOCKS), python.version())
            val packages = wheels.map { InstalledPackage(it.name, it.version, it.sha256) }
            if (installed.packages.toSet() == packages.toSet()) return false
            // Something can be left if the app was closed during the last attempt.
            folder.deleteRecursively()
            withContext(Dispatchers.IO) {
                installed.deleteLeftovers()
                installed.replace(packages) { target -> fill(target, wheels) }
            }
            true
        } finally {
            folder.deleteRecursively()
        }
    }

    private suspend fun fill(target: File, wheels: List<Wheel>) {
        download(wheels).forEach { unpack(it, target) }
        // It also starts without this, only slower.
        withTimeoutOrNull(PATIENCE) { python.compile(target) }
        if (withTimeoutOrNull(PATIENCE) { python.starts(target) } != true) {
            val version = wheels.first { it.name == InstalledGalleryDl.GALLERY_DL }.version
            throw DoesNotStartException("gallery-dl $version")
        }
    }

    private suspend fun download(wheels: List<Wheel>): List<File> = wheels.map { wheel ->
        File(folder, "${wheel.name}.whl").also {
            http.download(wheel.url, it, wheel.sha256, wheel.size)
        }
    }

    /** A wheel is a ZIP file whose content belongs next to that of the others. */
    private suspend fun unpack(wheel: File, target: File) {
        val root = target.canonicalPath + File.separator
        ZipInputStream(wheel.inputStream().buffered()).use { zip ->
            generateSequence(zip::getNextEntry).forEach { entry ->
                currentCoroutineContext().ensureActive()
                val file = File(target, entry.name)
                // A name with ".." in it could overwrite any other file of the app.
                if (!file.canonicalPath.startsWith(root)) {
                    throw IOException("${wheel.name} contains the path ${entry.name}")
                }
                // Manuals and the like for a computer.
                val isExtra = entry.name.substringBefore('/').endsWith(".data")
                if (!entry.isDirectory && !isExtra) {
                    file.parentFile?.mkdirs()
                    file.outputStream().use { zip.copyTo(it) }
                }
            }
        }
    }

    private companion object {
        /** Lets gallery-dl use a proxy whose address begins with `socks`. */
        const val SOCKS = "pysocks"
        val PATIENCE = 2.minutes
    }
}
