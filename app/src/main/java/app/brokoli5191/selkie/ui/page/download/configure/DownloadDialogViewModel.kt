package app.brokoli5191.selkie.ui.page.download.configure

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.PlaylistResult
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.media.MediaType
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Follows the user from a link to a task in the queue. */
class DownloadDialogViewModel(
    private val downloader: Downloader,
    private val lookup: MediaLookup,
) : ViewModel() {

    sealed interface SelectionState {
        data object Idle : SelectionState

        data class PlaylistSelection(val result: PlaylistResult) : SelectionState

        data class FormatSelection(val info: VideoInfo) : SelectionState
    }

    sealed interface SheetState {
        data object InputUrl : SheetState

        data class Configure(val urlList: List<String>) : SheetState

        data object Loading : SheetState

        data class Error(val action: Action.LookUp, val error: TaskError) : SheetState
    }

    sealed interface SheetValue {
        data object Expanded : SheetValue

        data object Hidden : SheetValue
    }

    sealed interface Action {
        data object HideSheet : Action

        data class ShowSheet(val urlList: List<String> = emptyList()) : Action

        data class ProceedWithURLs(val urlList: List<String>) : Action

        data object Reset : Action

        /** Asks what there is behind a link and shows it for a selection. */
        sealed interface LookUp : Action {
            val url: String
            val preferences: DownloadPreferences
        }

        data class FetchPlaylist(
            override val url: String,
            override val preferences: DownloadPreferences,
        ) : LookUp

        data class FetchFormats(
            override val url: String,
            val audioOnly: Boolean,
            override val preferences: DownloadPreferences,
        ) : LookUp

        data class DownloadWithPreset(
            val urlList: List<String>,
            val preferences: DownloadPreferences,
        ) : Action

        data class RunCommand(val url: String, val template: CommandTemplate) : Action
    }

    private val mutableSelection = MutableStateFlow<SelectionState>(SelectionState.Idle)
    private val mutableSheet = MutableStateFlow<SheetState>(SheetState.InputUrl)
    private val mutableSheetValue = MutableStateFlow<SheetValue>(SheetValue.Hidden)

    val selectionStateFlow: StateFlow<SelectionState> = mutableSelection.asStateFlow()
    val sheetStateFlow: StateFlow<SheetState> = mutableSheet.asStateFlow()
    val sheetValueFlow: StateFlow<SheetValue> = mutableSheetValue.asStateFlow()

    private var running: Job? = null

    /** Nothing is on the screen that belongs to a new download. */
    val isIdle: Boolean
        get() =
            mutableSheetValue.value == SheetValue.Hidden &&
                mutableSelection.value == SelectionState.Idle

    fun postAction(action: Action) {
        when (action) {
            is Action.ShowSheet -> show(action.urlList)
            is Action.ProceedWithURLs -> mutableSheet.value = SheetState.Configure(action.urlList)
            is Action.LookUp -> lookUp(action)
            is Action.DownloadWithPreset -> download(action)
            is Action.RunCommand -> runCommand(action)
            Action.HideSheet -> hide()
            Action.Reset -> mutableSelection.value = SelectionState.Idle
        }
    }

    private fun show(urls: List<String>) {
        running?.cancel()
        mutableSelection.value = SelectionState.Idle
        mutableSheet.value = if (urls.isEmpty()) SheetState.InputUrl else SheetState.Configure(urls)
        mutableSheetValue.value = SheetValue.Expanded
    }

    private fun hide() {
        running?.cancel()
        mutableSheetValue.value = SheetValue.Hidden
    }

    private fun lookUp(action: Action.LookUp) {
        // The button reacts for a moment longer than it can be seen.
        running?.cancel()
        mutableSheet.value = SheetState.Loading
        running = viewModelScope.launch {
            val preferences = action.preferences
            val result =
                when (action) {
                    is Action.FetchPlaylist ->
                        lookup.lookUp(action.url, preferences, wholePlaylist = true)

                    is Action.FetchFormats -> {
                        val type = if (action.audioOnly) MediaType.Audio else MediaType.Video
                        lookup.lookUp(action.url, preferences.copy(type = type))
                    }
                }
            when (result) {
                is MediaLookup.Result.Media -> select(SelectionState.FormatSelection(result.info))

                is MediaLookup.Result.Playlist ->
                    select(SelectionState.PlaylistSelection(result.playlist))

                is MediaLookup.Result.Failed ->
                    mutableSheet.value = SheetState.Error(action, result.error)
            }
        }
    }

    private fun select(selection: SelectionState) {
        mutableSelection.value = selection
        mutableSheetValue.value = SheetValue.Hidden
    }

    private fun download(action: Action.DownloadWithPreset) {
        downloader.enqueue(
            action.urlList.map { Task(url = it, job = Task.Job.Media(action.preferences)) },
        )
        hide()
    }

    private fun runCommand(action: Action.RunCommand) {
        downloader.enqueue(Task(url = action.url, job = Task.Job.Command(action.template)))
        hide()
    }
}
