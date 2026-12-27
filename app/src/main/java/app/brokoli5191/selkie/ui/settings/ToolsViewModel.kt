package app.brokoli5191.selkie.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.ToolUpdates
import app.brokoli5191.selkie.settings.UpdateInterval
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.update.UpdateProblem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Whether a program is current. */
sealed interface ToolStatus {
    /** @param lastCheck in milliseconds since 1970, or 0 if there was none */
    data class NotChecked(val lastCheck: Long) : ToolStatus

    data object Checking : ToolStatus

    data object Updating : ToolStatus

    /** The new version is there, but the running downloads still use the old one. */
    data object Waiting : ToolStatus

    data object Current : ToolStatus

    data object Installed : ToolStatus

    data object Updated : ToolStatus

    data class Failed(val problem: UpdateProblem) : ToolStatus
}

/** @param version null if the program is not there */
data class ToolState(val version: String?, val status: ToolStatus)

private fun ToolUpdates.State.toStatus(lastCheck: Long): ToolStatus =
    when (this) {
        ToolUpdates.State.Idle -> ToolStatus.NotChecked(lastCheck)
        ToolUpdates.State.Running -> ToolStatus.Checking
        ToolUpdates.State.UpToDate -> ToolStatus.Current
        ToolUpdates.State.Installed -> ToolStatus.Installed
        ToolUpdates.State.Updated -> ToolStatus.Updated
        is ToolUpdates.State.Failed -> ToolStatus.Failed(problem)
    }

/**
 * @param isUpdating whether a newer version was found, also if nobody has asked for it
 * @param version empty until yt-dlp is unpacked for the first time
 */
private fun ytDlpState(
    result: ToolUpdates.State,
    isUpdating: Boolean,
    version: String,
    lastCheck: Long,
    tasks: List<Task>,
) =
    ToolState(
        version = version.ifEmpty { null },
        status =
            when {
                !isUpdating -> result.toStatus(lastCheck)
                tasks.any { it.state.usesYtDlp } -> ToolStatus.Waiting
                else -> ToolStatus.Updating
            },
    )

private fun galleryDlState(result: ToolUpdates.State, version: String?, lastCheck: Long) =
    ToolState(version, result.toStatus(lastCheck))

/** How often the programs are updated by themselves, or null for never. */
var Settings.toolInterval: UpdateInterval?
    get() = this[Updates.Interval].takeIf { this[Updates.Automatic] }
    set(value) {
        this[Updates.Automatic] = value != null
        if (value != null) this[Updates.Interval] = value
    }

/** Keeps the programs current that do the downloading. */
class ToolsViewModel(
    private val updatesOf: (Tool) -> ToolUpdates,
    private val settings: Settings,
    updater: YtDlpUpdater,
    installedYtDlp: InstalledYtDlp,
    private val installedGalleryDl: InstalledGalleryDl,
    downloader: Downloader,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    val ytDlp: StateFlow<ToolState> =
        combine(
                updatesOf(Tool.YtDlp).state,
                updater.updating,
                installedYtDlp.version,
                settings.flow(Memory.lastUpdate(Tool.YtDlp)),
                downloader.tasks,
                ::ytDlpState,
            )
            .toState(
                ytDlpState(
                    result = updatesOf(Tool.YtDlp).state.value,
                    isUpdating = updater.updating.value,
                    version = installedYtDlp.version.value,
                    lastCheck = settings[Memory.lastUpdate(Tool.YtDlp)],
                    tasks = downloader.tasks.value,
                ),
            )

    val galleryDl: StateFlow<ToolState> =
        combine(
                updatesOf(Tool.GalleryDl).state,
                installedGalleryDl.version,
                settings.flow(Memory.lastUpdate(Tool.GalleryDl)),
                ::galleryDlState,
            )
            .toState(
                galleryDlState(
                    result = updatesOf(Tool.GalleryDl).state.value,
                    version = installedGalleryDl.version.value,
                    lastCheck = settings[Memory.lastUpdate(Tool.GalleryDl)],
                ),
            )

    private fun Flow<ToolState>.toState(initial: ToolState) =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** Also installs a program that is not there. */
    fun update(tool: Tool) = updatesOf(tool).start()

    /** What was found in the other channel says nothing about this one. */
    fun choose(channel: YtDlpChannel) {
        settings[Updates.Channel] = channel
        updatesOf(Tool.YtDlp).forgetResult()
    }

    /** Downloads that use it go on until they are done. */
    fun removeGalleryDl() {
        updatesOf(Tool.GalleryDl).forgetResult()
        viewModelScope.launch(dispatcher) { installedGalleryDl.remove() }
    }
}
