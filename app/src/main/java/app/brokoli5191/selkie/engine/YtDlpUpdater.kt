package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.net.download
import java.io.File
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient

/** This phone cannot run a new version of yt-dlp. */
class DoesNotStartException(program: String) : IOException("$program does not start on this device")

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
    private val maxHold: Duration = MAX_HOLD,
    private val starts: suspend (File) -> Boolean,
) {
    private val mutex = Mutex()
    private val mutableUpdating = MutableStateFlow(false)
    private val mutableHoldsTasks = MutableStateFlow(false)

    /** True from the moment a newer version is found until it is in place. */
    val updating: StateFlow<Boolean> = mutableUpdating.asStateFlow()

    /**
     * True while no new task shall begin, so that the running ones come to an end and the files can
     * be swapped. This does not last for ever: a recording can run for hours, and the rest of the
     * queue need not wait for it. The update then takes the next moment in which nothing runs.
     */
    val holdsTasks: StateFlow<Boolean> = mutableHoldsTasks.asStateFlow()

    /**
     * Installs the newest version of [channel]. Whoever calls while an update is running waits for
     * that one.
     *
     * @return false if there is nothing newer
     * @throws IOException if the update fails. The version in use stays as it is.
     */
    suspend fun update(channel: YtDlpChannel): Boolean = mutex.withLock {
        val release = releases.latest(channel)
        if (!release.isUpdate(channel)) return false
        coroutineScope {
            mutableUpdating.value = true
            mutableHoldsTasks.value = true
            val limit = launch {
                delay(maxHold)
                mutableHoldsTasks.value = false
            }
            try {
                install(release)
            } finally {
                limit.cancel()
                mutableHoldsTasks.value = false
                mutableUpdating.value = false
            }
        }
        return true
    }

    /**
     * There are days without a nightly build, and then the last release is newer. But whoever
     * leaves the nightly builds wants to go back to the release.
     */
    private fun YtDlpRelease.isUpdate(channel: YtDlpChannel): Boolean {
        val difference = compareYtDlpVersions(version, installed.version.value)
        return difference > 0 || difference < 0 && channel == YtDlpChannel.Stable
    }

    private suspend fun install(release: YtDlpRelease) {
        // Something can be left if the app was closed during the last update.
        folder.deleteRecursively()
        val candidate = File(folder, "yt-dlp-${release.version}")
        try {
            http.download(release.url, candidate, release.sha256)
            if (withTimeoutOrNull(START_TIMEOUT) { starts(candidate) } != true) {
                throw DoesNotStartException("yt-dlp ${release.version}")
            }
            gate.replace { installed.replace(candidate, release.version) }
        } finally {
            candidate.delete()
        }
    }

    private companion object {
        val MAX_HOLD = 10.minutes
        val START_TIMEOUT = 1.minutes
    }
}
