package app.brokoli5191.selkie.update

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.net.unfinished
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.util.ProjectLinks
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keeps the installed app up to date with Selkie's own GitHub releases. */
class AppUpdates(
    private val context: Context,
    private val settings: Settings,
    private val client: ReleaseClient = ReleaseClient(RELEASES_URL),
    private val installed: AppVersion? = AppVersion.parse(BuildConfig.VERSION_NAME),
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** What the app knows about new versions since it was started. */
    sealed interface Check {
        data object NotYet : Check

        data object Running : Check

        data object Done : Check

        data class Failed(val problem: UpdateProblem) : Check
    }

    /** What has become of the file for the [available] version. */
    sealed interface Apk {
        data object Missing : Apk

        /** @param percent how much of it is there */
        data class Loading(val percent: Int) : Apk

        data class Failed(val problem: UpdateProblem) : Apk

        /** It is complete and can be installed. */
        data object Ready : Apk
    }

    private val mutableCheck = MutableStateFlow<Check>(Check.NotYet)
    val check: StateFlow<Check> = mutableCheck.asStateFlow()

    private val mutableAvailable = MutableStateFlow<AvailableUpdate?>(null)

    /** What the last check has found, also if the user does not want it. */
    val available: StateFlow<AvailableUpdate?> = mutableAvailable.asStateFlow()

    private val mutableApk = MutableStateFlow<Apk>(Apk.Missing)
    val apk: StateFlow<Apk> = mutableApk.asStateFlow()

    // Up to Android 10, other apps could replace it in the storage that all of them share.
    private val file = File(context.cacheDir, "apk/latest.apk")

    // The page and the start of the app work in different threads.
    @Volatile private var loading: Job? = null

    /**
     * Looks for a new version. The answer is in [check] and [available].
     *
     * @param least how long it takes at least, see [lasting]
     */
    suspend fun check(least: Duration = Duration.ZERO) {
        val before = check.value
        if (before == Check.Running || !mutableCheck.compareAndSet(before, Check.Running)) return
        mutableCheck.value =
            try {
                do {
                    val withPreReleases = settings[Updates.AppPreReleases]
                    offer(lasting(least) { newest(withPreReleases) })
                    // Somebody may have turned them on or off in the meantime.
                } while (withPreReleases != settings[Updates.AppPreReleases])
                Check.Done
            } catch (e: CancellationException) {
                mutableCheck.value = before
                throw e
            } catch (e: Exception) {
                Log.w("AppUpdates", "Could not look for a new version", e)
                Check.Failed(UpdateProblem.of(e))
            }
    }

    /**
     * Checks once a day if the user wants that, and after a start if there was something to offer
     * before it. If it fails, nobody needs to know.
     */
    suspend fun checkIfDue() {
        val age = now() - settings[Memory.AppCheck]
        val isDue = age !in 0 until 1.days.inWholeMilliseconds
        if (settings[Updates.App] && (isDue || hasForgottenOffer())) check()
    }

    /** Only its number is remembered, not where to get it. */
    private fun hasForgottenOffer(): Boolean {
        val found = AppVersion.parse(settings[Memory.FoundApp]) ?: return false
        return available.value == null &&
            installed != null &&
            found > installed &&
            !isSkipped(found)
    }

    private fun isSkipped(version: AppVersion) = version.toString() == settings[Memory.SkippedApp]

    /**
     * Nobody hears about the [available] version any more, only about the next one.
     *
     * @return the version that is skipped now
     */
    fun skip(): AppVersion? {
        val version = available.value?.version ?: return null
        settings[Memory.SkippedApp] = version.toString()
        cancelDownload()
        return version
    }

    /** Offers a version again that was skipped. */
    fun forgetSkipped() {
        settings[Memory.SkippedApp] = ""
    }

    /** Null if the app is up to date or nothing has been released yet. */
    private suspend fun newest(withPreReleases: Boolean): AvailableUpdate? = installed?.let {
        ReleaseSelector.select(
            releases = client.releases(),
            installed = it,
            includePreReleases = withPreReleases,
            supportedAbis = Build.SUPPORTED_ABIS.asList(),
        )
    }

    private suspend fun offer(update: AvailableUpdate?) {
        settings[Memory.AppCheck] = now()
        settings[Memory.FoundApp] = update?.version?.toString().orEmpty()
        if (update?.asset != available.value?.asset) {
            loading?.cancelAndJoin()
            mutableApk.value =
                if (update != null && isDownloaded(update.asset)) Apk.Ready else Apk.Missing
        }
        mutableAvailable.value = update
    }

    /** Downloads the [available] version. It goes on in [scope] when the user leaves the page. */
    fun download(scope: CoroutineScope) {
        val update = available.value ?: return
        val before = apk.value
        if (before is Apk.Loading || !mutableApk.compareAndSet(before, Apk.Loading(0))) return
        // It has to begin at once. Otherwise nobody would notice if it is canceled before that.
        loading =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                mutableApk.value =
                    try {
                        client.download(update.asset, file).collect {
                            if (it is ApkDownload.Progress)
                                mutableApk.value = Apk.Loading(it.percent)
                        }
                        Apk.Ready
                    } catch (e: CancellationException) {
                        mutableApk.value = Apk.Missing
                        throw e
                    } catch (e: Exception) {
                        Log.w("AppUpdates", "Could not download ${update.version}", e)
                        Apk.Failed(UpdateProblem.of(e))
                    }
            }
    }

    fun cancelDownload() {
        loading?.cancel()
    }

    /** Hands the APK to Android, which asks the user. Returns null if somebody has deleted it. */
    fun installIntent(): Intent? {
        if (!file.exists()) {
            mutableApk.value = Apk.Missing
            return null
        }
        val uri = FileProvider.getUriForFile(context, SavedFiles.authority(context), file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** Whether there is an APK that somebody has downloaded but not installed. */
    suspend fun hasDownload(): Boolean = withContext(Dispatchers.IO) { file.exists() }

    /** Removes the downloaded APK once it is installed, skipped or of no use any more. */
    fun deleteOutdatedApk() {
        // Android can end the app in the middle of a download.
        if (loading == null) file.unfinished.delete()
        val file = file
        if (!file.exists()) return
        val downloaded = versionOf(file)
        val isWanted =
            downloaded != null &&
                installed != null &&
                downloaded > installed &&
                !isSkipped(downloaded)
        if (!isWanted) file.delete()
    }

    private fun versionOf(apk: File): AppVersion? =
        AppVersion.parse(
            context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)?.versionName,
        )

    /**
     * Android 11 ends the app in the moment in which the user allows it to install others. After
     * that nobody wants to download everything again.
     */
    private suspend fun isDownloaded(asset: ReleaseAsset): Boolean =
        withContext(Dispatchers.IO) {
            val file = file
            file.length() == asset.size && file.sha256().equals(asset.sha256, ignoreCase = true)
        }

    private companion object {
        /** Without a number, thirty test versions would hide the one that is for everybody. */
        const val RELEASES_URL =
            "https://api.github.com/repos/${ProjectLinks.OWNER}/${ProjectLinks.NAME}/releases" +
                "?per_page=100"
    }
}

private fun File.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    forEachBlock(64 * 1024) { bytes, count -> digest.update(bytes, 0, count) }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
