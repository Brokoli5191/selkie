package app.brokoli5191.selkie.ui.settings

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.AvailableUpdate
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

    data class Outdated(val update: AvailableUpdate, val apk: AppUpdates.Apk) : AppStatus
}

/** A new version stays in view while somebody looks for an even newer one. */
fun appStatus(
    check: AppUpdates.Check,
    available: AvailableUpdate?,
    apk: AppUpdates.Apk,
    lastCheck: Long,
): AppStatus =
    if (available != null) {
        AppStatus.Outdated(available, apk)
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

private fun stateOf(
    check: AppUpdates.Check,
    available: AvailableUpdate?,
    apk: AppUpdates.Apk,
    lastCheck: Long,
    tasks: List<Task>,
) =
    AppUpdateState(
        version = BuildConfig.VERSION_NAME,
        status = appStatus(check, available, apk, lastCheck),
        isDownloading = tasks.any { it.state.isRunning },
    )

class AppUpdateViewModel(
    private val updates: AppUpdates,
    private val settings: Settings,
    private val appScope: CoroutineScope,
    downloader: Downloader,
) : ViewModel() {
    val state: StateFlow<AppUpdateState> =
        combine(
                updates.check,
                updates.available,
                updates.apk,
                settings.flow(Memory.AppCheck),
                downloader.tasks,
                ::stateOf,
            )
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue =
                    stateOf(
                        check = updates.check.value,
                        available = updates.available.value,
                        apk = updates.apk.value,
                        lastCheck = settings[Memory.AppCheck],
                        tasks = downloader.tasks.value,
                    ),
            )

    init {
        val check = updates.check.value
        val isAnswered = check == AppUpdates.Check.Running || check == AppUpdates.Check.Done
        if (!isAnswered) {
            viewModelScope.launch {
                // Whoever has downloaded a version wants to see it here again after a restart.
                if (settings[Updates.App] || updates.hasDownload()) updates.check()
            }
        }
    }

    fun look() {
        viewModelScope.launch { updates.check() }
    }

    fun offerPreReleases(isOn: Boolean) {
        settings[Updates.AppPreReleases] = isOn
        look()
    }

    fun download() = updates.download(appScope)

    fun cancelDownload() = updates.cancelDownload()

    fun installIntent(): Intent? = updates.installIntent()
}
