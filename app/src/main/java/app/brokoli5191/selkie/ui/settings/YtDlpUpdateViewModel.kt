package app.brokoli5191.selkie.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.UpdateInterval
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.settings.YtDlpUpdates
import app.brokoli5191.selkie.update.UpdateProblem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Whether yt-dlp is current. */
sealed interface YtDlpStatus {
    /** @param lastCheck in milliseconds since 1970, or 0 if there was none */
    data class NotChecked(val lastCheck: Long) : YtDlpStatus

    data object Checking : YtDlpStatus

    data object Updating : YtDlpStatus

    /** The new version is there, but the running downloads still use the old one. */
    data object Waiting : YtDlpStatus

    data object Current : YtDlpStatus

    data object Updated : YtDlpStatus

    data class Failed(val problem: UpdateProblem) : YtDlpStatus
}

/**
 * @param isUpdating whether a newer version was found, also if nobody has asked for it
 * @param isDownloading whether a download is running
 */
fun ytDlpStatus(
    result: YtDlpUpdates.State,
    isUpdating: Boolean,
    isDownloading: Boolean,
    lastCheck: Long,
): YtDlpStatus =
    if (isUpdating) {
        if (isDownloading) YtDlpStatus.Waiting else YtDlpStatus.Updating
    } else {
        when (result) {
            YtDlpUpdates.State.Idle -> YtDlpStatus.NotChecked(lastCheck)
            YtDlpUpdates.State.Running -> YtDlpStatus.Checking
            YtDlpUpdates.State.UpToDate -> YtDlpStatus.Current
            YtDlpUpdates.State.Updated -> YtDlpStatus.Updated
            is YtDlpUpdates.State.Failed -> YtDlpStatus.Failed(result.problem)
        }
    }

/** @param version empty until yt-dlp is unpacked for the first time */
data class YtDlpUpdateState(val version: String, val status: YtDlpStatus)

private fun stateOf(
    result: YtDlpUpdates.State,
    isUpdating: Boolean,
    version: String,
    lastCheck: Long,
    tasks: List<Task>,
) =
    YtDlpUpdateState(
        version = version,
        status =
            ytDlpStatus(
                result = result,
                isUpdating = isUpdating,
                isDownloading = tasks.any { it.state.isRunning },
                lastCheck = lastCheck,
            ),
    )

/** How often yt-dlp is updated by itself, or null for never. */
var Settings.ytDlpInterval: UpdateInterval?
    get() = this[Updates.Interval].takeIf { this[Updates.YtDlp] }
    set(value) {
        this[Updates.YtDlp] = value != null
        if (value != null) this[Updates.Interval] = value
    }

class YtDlpUpdateViewModel(
    private val updates: YtDlpUpdates,
    private val settings: Settings,
    updater: YtDlpUpdater,
    installed: InstalledYtDlp,
    downloader: Downloader,
) : ViewModel() {
    val state: StateFlow<YtDlpUpdateState> =
        combine(
                updates.state,
                updater.updating,
                installed.version,
                settings.flow(Memory.YtDlpUpdate),
                downloader.tasks,
                ::stateOf,
            )
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue =
                    stateOf(
                        result = updates.state.value,
                        isUpdating = updater.updating.value,
                        version = installed.version.value,
                        lastCheck = settings[Memory.YtDlpUpdate],
                        tasks = downloader.tasks.value,
                    ),
            )

    fun update() = updates.start()

    /** What was found in the other channel says nothing about this one. */
    fun choose(channel: YtDlpChannel) {
        settings[Updates.Channel] = channel
        updates.forgetResult()
    }
}
