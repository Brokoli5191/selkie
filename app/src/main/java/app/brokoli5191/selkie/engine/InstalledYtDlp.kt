package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.storage.sync
import app.brokoli5191.selkie.storage.writeAtomically
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The yt-dlp file in use. Its version stands in a small file next to it. */
class InstalledYtDlp(private val file: File) {
    private val versionFile = File(file.path + ".version")
    private val mutableVersion = MutableStateFlow(readVersion())

    /** Empty until yt-dlp is unpacked for the first time. */
    val version: StateFlow<String> = mutableVersion.asStateFlow()

    /** Puts [candidate] in place in one step, so that there is always a complete file. */
    fun replace(candidate: File, version: String) {
        file.parentFile?.mkdirs()
        if (!candidate.renameTo(file)) throw IOException("Could not replace $file")
        mutableVersion.value = version
        // If this fails, the same version is downloaded a second time some day, and that is all.
        runCatching { versionFile.writeAtomically(version) }
    }

    /**
     * Installs the yt-dlp that came with the app if it is newer than the one in use. That is the
     * case at the first start and after most updates of the app.
     */
    fun replaceIfOlder(bundledVersion: String, open: () -> InputStream) {
        if (file.exists() && compareYtDlpVersions(version.value, bundledVersion) >= 0) return
        val candidate = File(file.path + ".new")
        candidate.parentFile?.mkdirs()
        open().use { input ->
            FileOutputStream(candidate).use { output ->
                input.copyTo(output)
                output.sync()
            }
        }
        replace(candidate, bundledVersion)
    }

    private fun readVersion() = runCatching { versionFile.readText().trim() }.getOrDefault("")
}

/** Versions are dates such as `2026.12.12`, those of nightly builds have a fourth part. */
fun compareYtDlpVersions(a: String, b: String): Int {
    val left = a.split('.').map { it.toIntOrNull() ?: 0 }
    val right = b.split('.').map { it.toIntOrNull() ?: 0 }
    return (0 until maxOf(left.size, right.size)).firstNotNullOfOrNull { i ->
        left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 }).takeIf { it != 0 }
    } ?: 0
}
