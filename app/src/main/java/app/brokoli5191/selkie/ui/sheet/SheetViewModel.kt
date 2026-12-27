package app.brokoli5191.selkie.ui.sheet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.database.CommandDao
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.choosesLike
import app.brokoli5191.selkie.download.toTask
import app.brokoli5191.selkie.download.toTasks
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.DownloadKind.Command
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Turns links into tasks for the queue. */
class SheetViewModel(
    private val lookup: MediaLookup,
    private val downloader: Downloader,
    private val settings: Settings,
    private val downloadSettings: DownloadSettings,
    private val commands: CommandDao,
    /** Whether answers take longer because the programs have to be unpacked first. */
    val isSettingUp: Flow<Boolean> = flowOf(false),
) : ViewModel() {
    private val mutableState = MutableStateFlow(SheetState())
    val state: StateFlow<SheetState> = mutableState.asStateFlow()

    /** Null until they have been read. */
    val templates: StateFlow<List<CommandTemplate>?> =
        commands.templates().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var question: Job? = null
    private var playlistQuestion: Job? = null

    init {
        viewModelScope.launch {
            templates.collect {
                val hasLostCommand = it?.isEmpty() == true && state.value.kind == Command
                if (hasLostCommand) choose(DownloadKind.Video)
            }
        }
    }

    /** Opens the sheet for [links], or to ask for some. Whatever was in it before is gone. */
    fun open(links: List<String> = emptyList()) {
        stopAsking()
        mutableState.value = SheetState(Step.Links, kind = firstKind(templates.value))
        if (links.isNotEmpty()) take(links)
    }

    /** @param templates null if nobody knows yet whether there are some */
    private fun firstKind(templates: List<CommandTemplate>?): DownloadKind =
        when (settings[Formats.Start]) {
            StartType.LastUsed -> {
                val last = settings[Memory.LastType]
                val canStart =
                    last != Command || settings[Behavior.Commands] && templates?.isEmpty() != true
                if (canStart) last else DownloadKind.Video
            }

            StartType.Video -> DownloadKind.Video
            StartType.Audio -> DownloadKind.Audio
        }

    fun editLinks() = mutableState.update { it.copy(step = Step.Links) }

    fun take(links: List<String>) {
        val isNew = links != state.value.links
        if (isNew) stopAsking()
        mutableState.update {
            if (isNew) SheetState(Step.Options, links, it.kind) else it.copy(step = Step.Options)
        }
        askIfUseful()
    }

    /** The last one cannot go, there would be nothing left to talk about. */
    fun remove(link: String) {
        val links = state.value.links
        if (links.size > 1) take(links - link)
    }

    fun choose(kind: DownloadKind) {
        mutableState.update { it.copy(kind = kind) }
        askIfUseful()
    }

    private fun askIfUseful() {
        val state = state.value
        if (
            settings[Behavior.Preview] &&
                state.answer == Answer.None &&
                state.links.size == 1 &&
                state.kind != Command
        ) {
            ask()
        }
    }

    fun ask() {
        question?.cancel()
        mutableState.update { it.copy(answer = Answer.Loading) }
        question = viewModelScope.launch {
            val answer = answerFor(wholePlaylist = false)
            mutableState.update {
                val hasNoPicture = (answer as? Answer.Media)?.info?.isSoundOnly == true
                it.copy(
                    answer = answer,
                    kind =
                        if (hasNoPicture && it.kind == DownloadKind.Video) DownloadKind.Audio
                        else it.kind,
                )
            }
        }
    }

    fun askForPlaylist() {
        playlistQuestion?.cancel()
        mutableState.update { it.copy(wholePlaylist = Answer.Loading) }
        playlistQuestion = viewModelScope.launch {
            val answer = answerFor(wholePlaylist = true)
            mutableState.update { it.copy(wholePlaylist = answer) }
        }
    }

    private suspend fun answerFor(wholePlaylist: Boolean): Answer {
        val preferences = preferences(state.value.kind)
        val link = state.value.links.single()
        return when (val result = lookup.lookUp(link, preferences, wholePlaylist)) {
            is MediaLookup.Result.Media -> Answer.Media(result.info, preferences)
            is MediaLookup.Result.Playlist -> Answer.Playlist(result.playlist)
            is MediaLookup.Result.Failed -> Answer.Failed(result.error)
        }
    }

    /** Whether yt-dlp will take what it has suggested. The settings can have changed since then. */
    fun willTakeSuggestion(state: SheetState): Boolean {
        val answer = state.answer as? Answer.Media ?: return false
        return answer.lookedUpFor.choosesLike(preferences(state.kind), answer.info.isSoundOnly)
    }

    private fun preferences(kind: DownloadKind) =
        downloadSettings.preferences(kind.type ?: MediaType.Video)

    private fun stopAsking() {
        question?.cancel()
        playlistQuestion?.cancel()
    }

    fun showFormats() {
        mutableState.update { it.copy(step = Step.Formats) }
        if (state.value.answer == Answer.None) ask()
    }

    fun showPlaylist() {
        mutableState.update { it.copy(step = Step.Playlist) }
        if (state.value.playlist == Answer.None) askForPlaylist()
    }

    /** From one of the pages back to the sheet. */
    fun back() = mutableState.update { it.copy(step = Step.Options) }

    /** Downloads everything the way the settings say. It does not wait for an answer. */
    fun download() = finish(newTasks(templates.value.orEmpty()))

    /** The same for somebody who does not want to see the sheet. */
    suspend fun downloadAtOnce(links: List<String>) {
        stopAsking()
        val templates = commands.templates().first()
        mutableState.value = SheetState(Step.Options, links, firstKind(templates))
        finish(newTasks(templates))
    }

    private fun newTasks(templates: List<CommandTemplate>): List<Task> {
        val state = state.value
        if (state.kind == Command) {
            val template = templates.chosen(settings) ?: return emptyList()
            return listOf(Task(state.links.joinToString("\n"), Task.Job.Command(template)))
        }
        val preferences = preferences(state.kind)
        // Only a single link can have an answer.
        val link = state.links.first()
        return when (val answer = state.answer) {
            is Answer.Media -> listOf(answer.info.toTask(link, preferences, answer.lookedUpFor))
            is Answer.Playlist -> listOf(answer.playlist.toTask(link, preferences))
            else -> state.links.map { Task(it, Task.Job.Media(preferences)) }
        }
    }

    /** Downloads what was picked on the page with the formats. */
    fun download(choice: FormatChoice) {
        val answer = state.value.answer as? Answer.Media ?: return
        val preferences =
            downloadSettings.preferences(
                type = state.value.kind.type ?: MediaType.Video,
                withSubtitles = choice.hasSubtitles,
            )
        finish(listOf(answer.info.toTask(preferences, choice)))
    }

    /** @param positions the chosen videos of a playlist, counted from 1 */
    fun download(positions: List<Int>) {
        val answer = state.value.playlist as? Answer.Playlist ?: return
        finish(answer.playlist.toTasks(positions, preferences(state.value.kind)))
    }

    private fun finish(tasks: List<Task>) {
        // The sheet needs a moment to slide out, and a second tap in that time does not count.
        if (tasks.isEmpty() || state.value.isDone) return
        downloader.enqueue(tasks)
        settings[Memory.LastType] = state.value.kind
        settings[Memory.SavedLinks] -= state.value.links.toSet()
        done()
    }

    fun saveForLater() {
        settings[Memory.SavedLinks] = (settings[Memory.SavedLinks] + state.value.links).distinct()
        done()
    }

    private fun done() {
        stopAsking()
        mutableState.update { it.copy(isDone = true) }
    }

    fun close() {
        stopAsking()
        mutableState.value = SheetState()
    }

    /** Somebody has turned the phone while the sheet was sliding out. */
    fun forgetIfDone() {
        if (state.value.isDone) close()
    }
}

/** The template that was used last, as long as it is there. */
fun List<CommandTemplate>.chosen(settings: Settings): CommandTemplate? =
    find { it.id == settings[Behavior.Template] } ?: firstOrNull()
