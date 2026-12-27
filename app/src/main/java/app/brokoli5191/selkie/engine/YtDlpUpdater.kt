package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.net.download
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient

/**
 * Replaces yt-dlp with a newer version.
 *
 * The updater of the library deletes the file and copies the new one in its place, also while a
 * process still reads from it. This one downloads next to it, checks the result and swaps the files
 * only while no yt-dlp process is running.
 */
class YtDlpUpdater(
    private val http: OkHttpClient,
    private val releases: YtDlpReleases,
    private val installed: InstalledYtDlp,
    private val gate: YtDlpGate,
    private val folder: File,
    private val starts: suspend (File) -> Boolean,
) {
    private val mutex = Mutex()
    private val mutableUpdating = MutableStateFlow(false)

    /** True from the moment a newer version is found until it is in place. */
    val updating: StateFlow<Boolean> = mutableUpdating.asStateFlow()

    /**
     * Installs the newest version of [channel]. Whoever calls while an update is running waits for
     * that one.
     *
     * @return false if that version is in use already
     * @throws IOException if the update fails. The version in use stays as it is.
     */
    suspend fun update(channel: YtDlpChannel): Boolean = mutex.withLock {
        val release = releases.latest(channel)
        if (release.version == installed.version.value) return false
        mutableUpdating.value = true
        val candidate = File(folder, "yt-dlp-${release.version}")
        try {
            http.download(release.url, candidate, release.sha256)
            if (!starts(candidate)) {
                throw IOException("yt-dlp ${release.version} does not start on this device")
            }
            gate.replace { installed.replace(candidate, release.version) }
        } finally {
            candidate.delete()
            mutableUpdating.value = false
        }
        return true
    }
}
