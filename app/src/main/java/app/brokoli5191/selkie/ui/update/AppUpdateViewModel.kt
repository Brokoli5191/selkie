package app.brokoli5191.selkie.ui.update

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.settings.installSettings
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.AppVersion
import app.brokoli5191.selkie.update.AvailableUpdate
import app.brokoli5191.selkie.update.LookingTime
import app.brokoli5191.selkie.update.UpdateProblem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Whether Selkie is current. */
sealed interface AppStatus {
    /**
     * Nobody has looked since the app was started.
     *
     * @param lastCheck in milliseconds since 1970, or 0 if there was none
     */
    data class NotChecked(val lastCheck: Long) : AppStatus

    data object Checking : AppStatus

    data class CheckFailed(val problem: UpdateProblem) : AppStatus

    data object Current : AppStatus

    /** There is a new [version], but the user does not want it. */
    data class Skipped(val version: AppVersion) : AppStatus

    data class Outdated(val update: AvailableUpdate, val apk: AppUpdates.Apk) : AppStatus
}

/**
 * A new version stays in view while somebody looks for an even newer one.
 *
 * @param skipped the version that the user does not want
 */
fun appStatus(
    check: AppUpdates.Check,
    available: AvailableUpdate?,
    apk: AppUpdates.Apk,
    lastCheck: Long,
    skipped: String,
): AppStatus =
    if (available != null) {
        if (available.version.toString() == skipped) AppStatus.Skipped(available.version)
        else AppStatus.Outdated(available, apk)
    } else {
        when (check) {
            AppUpdates.Check.NotYet -> AppStatus.NotChecked(lastCheck)
            AppUpdates.Check.Running -> AppStatus.Checking
            AppUpdates.Check.Done -> AppStatus.Current
            is AppUpdates.Check.Failed -> AppStatus.CheckFailed(check.problem)
        }
    }

/**
 * @param version the installed one
 * @param isDownloading whether installing a new version would stop a download
 */
data class AppUpdateState(
    val version: String,
    val status: AppStatus,
    val isDownloading: Boolean = false,
)

private fun stateOf(status: AppStatus, tasks: List<Task>) =
    AppUpdateState(BuildConfig.VERSION_NAME, status, tasks.any { it.state.isRunning })

/** Keeps up with new versions of Selkie, for the page about them and for the card on Home. */
class AppUpdateViewModel(
    private val updates: AppUpdates,
    private val settings: Settings,
    private val appScope: CoroutineScope,
    downloader: Downloader,
) : ViewModel() {
    private val status =
        combine(
            updates.check,
            updates.available,
            updates.apk,
            settings.flow(Memory.AppCheck),
            settings.flow(Memory.SkippedApp),
            ::appStatus,
        )

    val state: StateFlow<AppUpdateState> =
        combine(status, downloader.tasks, ::stateOf)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue =
                    stateOf(
                        status =
                            appStatus(
                                check = updates.check.value,
                                available = updates.available.value,
                                apk = updates.apk.value,
                                lastCheck = settings[Memory.AppCheck],
                                skipped = settings[Memory.SkippedApp],
                            ),
                        tasks = downloader.tasks.value,
                    ),
            )

    /** Looks unless somebody has done that since the start, or does not want it. */
    fun lookOnce() {
        val check = updates.check.value
        if (check == AppUpdates.Check.Running || check == AppUpdates.Check.Done) return
        viewModelScope.launch {
            // Whoever has downloaded a version wants to see it here again after a restart.
            if (settings[Updates.App] || updates.hasDownload()) updates.check()
        }
    }

    /** Looks because the user wants to know. That brings back a version that was skipped. */
    fun look() {
        updates.forgetSkipped()
        viewModelScope.launch { updates.check(LookingTime) }
    }

    fun offerPreReleases(isOn: Boolean) {
        settings[Updates.AppPreReleases] = isOn
        viewModelScope.launch { updates.check(LookingTime) }
    }

    fun download() = updates.download(appScope)

    fun cancelDownload() = updates.cancelDownload()

    /** @return the version that is skipped now */
    fun skip(): AppVersion? = updates.skip()

    fun undoSkip() = updates.forgetSkipped()

    fun installIntent(): Intent? = updates.installIntent()
}

/** Connects an [UpdateCard] with the rest of the app. */
internal class OfferActions(
    private val viewModel: AppUpdateViewModel,
    private val apps: OtherApps,
    private val context: Context,
    private val onSkipped: (version: String) -> Unit,
) : AppUpdateActions {
    override fun skipApp() {
        viewModel.skip()?.let { onSkipped(it.toString()) }
    }

    override fun downloadApp() = viewModel.download()

    override fun cancelDownload() = viewModel.cancelDownload()

    override fun installApp() {
        viewModel.installIntent()?.let(apps::start)
    }

    override fun allowInstalling() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) apps.start(context.installSettings())
    }
}
