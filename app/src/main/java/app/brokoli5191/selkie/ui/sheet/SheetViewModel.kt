package app.brokoli5191.selkie.ui.sheet

import android.os.Bundle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.database.CommandDao
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.LinkLookup
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.ToolRepair
import app.brokoli5191.selkie.download.choosesLike
import app.brokoli5191.selkie.download.obstacle
import app.brokoli5191.selkie.download.shortage
import app.brokoli5191.selkie.download.toTask
import app.brokoli5191.selkie.download.toTasks
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.isAboutPython
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.history.Wanted
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.DownloadKind.Command
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.storage.FreeSpace
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Turns links into tasks for the queue. */
class SheetViewModel(
    private val lookup: LinkLookup,
    private val downloader: Downloader,
    private val settings: Settings,
    private val downloadSettings: DownloadSettings,
    private val commands: CommandDao,
    private val history: History,
    private val repairOf: (Tool) -> ToolRepair,
    networks: Flow<NetworkState>,
    /** Whether answers take longer because the programs have to be unpacked first. */
    val isSettingUp: Flow<Boolean> = flowOf(false),
    private val measureSpace: suspend () -> FreeSpace = { FreeSpace.Unknown },
) : ViewModel() {
    private val mutableState = MutableStateFlow(SheetState())
    val state: StateFlow<SheetState> = mutableState.asStateFlow()

    /** Null until they have been read. */
    val templates: StateFlow<List<CommandTemplate>?> =
        commands.templates().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** What the downloads are going to wait for, or null if they can begin. */
    val obstacle: Flow<TaskState.Reason?> =
        combine(networks, settings.flow(Connection.MobileData), state) { network, allowed, state ->
                network.obstacle(allowed || state.allowsMobileData, state.allowsMeteredWifi)
            }
            .distinctUntilChanged()

    private val mutableFreeSpace = MutableStateFlow(FreeSpace.Unknown)
    /** As of the last time when somebody has come to this sheet. */
    val freeSpace: StateFlow<FreeSpace> = mutableFreeSpace.asStateFlow()

    /** A download that Android asks about first. It has to be here after a rotation. */
    internal val waitingForStorage = Waiting()

    private var question: Job? = null
    private var playlistQuestion: Job? = null
    private var openings = 0

    /** What slides out can still be touched for a moment, but there is no link in it any more. */
    private val isOver: Boolean
        get() = state.value.step == Step.Closed || state.value.isDone

    init {
        viewModelScope.launch {
            templates.collect {
                val hasLostCommand = it?.isEmpty() == true && state.value.kind == Command
                if (hasLostCommand) choose(DownloadKind.Video)
            }
        }
        lookForCopies(state.map { it.wanted })
        // A playlist can be long, and what the sheet shows does not have to wait for it.
        val playlists = state.map { (it.playlist as? Answer.Playlist)?.playlist }
        lookForCopies(
            playlists.distinctUntilChanged().map { it?.videos.orEmpty().filterNotNull() },
        )
        askAgainOnceOnline()
    }

    /**
     * Whoever has opened a link without a connection sees what is behind it as soon as there is
     * one. The networks are only watched for as long as that is the case.
     */
    private fun askAgainOnceOnline() {
        viewModelScope.launch {
            state
                .map { it.hasMissedNetwork }
                .distinctUntilChanged()
                .collectLatest { hasMissedNetwork ->
                    if (!hasMissedNetwork) return@collectLatest
                    // If the phone was online, the website is to blame, and asking does not help.
                    obstacle.first { it?.isOffline == true }
                    combine(obstacle, state) { obstacle, state ->
                            obstacle?.isOffline != true && state.isReadyToAsk
                        }
                        .first { it }
                    ask()
                }
        }
    }

    private val SheetState.hasMissedNetwork: Boolean
        get() = (answer as? Answer.Failed)?.error?.category == ErrorCategory.Network

    /** Somebody may be busy with something else that a new answer would disturb. */
    private val SheetState.isReadyToAsk: Boolean
        get() = step == Step.Options && kind != Command && !isDone

    /** Compares [things] with the history each time when one of both has changed. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun lookForCopies(things: Flow<List<Wanted>>) {
        viewModelScope.launch {
            things
                .distinctUntilChanged()
                .flatMapLatest { if (it.isEmpty()) emptyFlow() else history.copiesOf(it) }
                .collect { copies ->
                    mutableState.update { it.copy(copies = it.copies + copies) }
                }
        }
    }

    /** Opens the sheet for [links], or to ask for some. Whatever was in it before is gone. */
    fun open(links: List<String> = emptyList()) {
        stopAsking()
        val opening = ++openings
        mutableState.update {
            SheetState(
                step = Step.Links,
                kind = firstKind(templates.value),
                copies = it.copies,
                opening = opening,
            )
        }
        if (links.isNotEmpty()) take(links)
    }

    /** For the case that Android ends the app in the background, or null if nothing is open. */
    fun save(): Bundle? {
        val state = state.value
        // A task that has failed is still on Home.
        if (isOver || state.replaces != null) return null
        return Bundle().apply {
            putStringArrayList(LINKS, ArrayList(state.links))
            putInt(OPENING, state.opening)
            putBoolean(IS_EDITING, state.step == Step.Links)
        }
    }

    /** Opens the sheet with what [save] has kept. After a mere rotation it is still open. */
    fun restore(saved: Bundle) {
        if (state.value.step != Step.Closed) return
        // What somebody has typed is kept under this number, and open() counts up to it.
        openings = saved.getInt(OPENING) - 1
        open(saved.getStringArrayList(LINKS).orEmpty())
        if (saved.getBoolean(IS_EDITING)) editLinks()
    }

    /** Lets somebody choose again for a [task] that has failed because of the first choice. */
    fun chooseAgain(task: Task) {
        stopAsking()
        mutableState.value =
            SheetState(
                step = if (task.remedy == Remedy.ChooseVideos) Step.Playlist else Step.Formats,
                links = listOf(task.url),
                kind =
                    if (MediaType.Audio in task.types) DownloadKind.Audio else DownloadKind.Video,
                allowsMobileData = task.allowMobileData,
                allowsMeteredWifi = task.allowMeteredWifi,
                replaces = task.id,
                opening = ++openings,
            )
        ask()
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
            if (isNew) {
                SheetState(
                    step = Step.Options,
                    links = links,
                    kind = it.chosenKind,
                    copies = it.copies,
                    underWay = typesUnderWay(links, downloader.tasks.value),
                    allowsMobileData = it.allowsMobileData,
                    allowsMeteredWifi = it.allowsMeteredWifi,
                    opening = it.opening,
                )
            } else it.copy(step = Step.Options)
        }
        askIfUseful()
    }

    /** The last one cannot go, there would be nothing left to talk about. */
    fun remove(link: String) {
        val links = state.value.links
        if (links.size > 1) take(links - link)
    }

    fun choose(kind: DownloadKind) {
        mutableState.update { it.copy(kind = kind, chosenKind = kind) }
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

    /** Does what helps against an error, as far as nobody has to leave the sheet for it. */
    fun fix(remedy: Remedy) {
        if (isOver) return
        val state = state.value
        val isAboutPlaylist = state.step == Step.Playlist && !state.isAboutPlaylist
        val answer = if (isAboutPlaylist) state.wholePlaylist else state.answer
        val error = answer.problem?.error
        // Otherwise, the next answer would be the same.
        if (error?.category?.isAboutPython == true) repairOf(error.tool).allowUnpacking()
        val needsUpdate = remedy == Remedy.UpdateAndRetry || remedy == Remedy.InstallComponent
        val problem = error?.takeIf { needsUpdate }
        if (isAboutPlaylist) askForPlaylist(problem) else ask(problem)
    }

    /** @param problem what an update shall help against before it asks */
    private fun ask(problem: TaskError? = null) {
        question?.cancel()
        val before = state.value.answer
        mutableState.update { it.copy(answer = Answer.Loading, withImages = null) }
        question = viewModelScope.launch {
            answer(wholePlaylist = false, problem, before) { answer ->
                mutableState.update { it.with(answer) }
            }
            lookForImages()
        }
    }

    /** yt-dlp does not say that there are images next to the videos of a post. */
    private suspend fun lookForImages() {
        val state = state.value
        if (state.answer !is Answer.Media && state.answer !is Answer.Playlist) return
        val post = lookup.lookUpPicturesBeside(state.links.single()) ?: return
        mutableState.update { it.copy(withImages = post) }
    }

    /** Shows everything that is in the post, and not only its videos. */
    fun showImages() {
        if (isOver) return
        mutableState.update {
            val post = it.withImages ?: return@update it
            val hasNoPicture = (it.answer as? Answer.Media)?.info?.isSoundOnly == true
            it.copy(
                // Whoever comes from the page with the videos finds them here as well.
                step = Step.Options,
                answer = Answer.Images.of(post, it.answer),
                withImages = null,
                // The video stands next to them, also for those who wanted only its sound before.
                kind = if (hasNoPicture) DownloadKind.Audio else DownloadKind.Video,
            )
        }
    }

    /** @param change from the videos that somebody wanted so far to the new ones, see [Answer] */
    fun choose(change: (Set<Int>?) -> Set<Int>) = mutableState.update {
        val answer = (it.playlist as? Answer.Playlist)?.run { copy(chosen = change(chosen)) }
        when {
            answer == null -> it
            it.isAboutPlaylist -> it.copy(answer = answer)
            else -> it.copy(wholePlaylist = answer)
        }
    }

    fun toggle(part: PostPart) = changeChoice { it.toggled(part) }

    fun toggleAll() = changeChoice(Answer.Images::allToggled)

    private fun changeChoice(change: (Answer.Images) -> Answer.Images) = mutableState.update {
        if (it.answer is Answer.Images) it.copy(answer = change(it.answer)) else it
    }

    private fun SheetState.with(answer: Answer): SheetState {
        val hasNoPicture = (answer as? Answer.Media)?.info?.isSoundOnly == true
        // The page may have got the same answer first, and somebody has chosen from it already.
        val known = wholePlaylist as? Answer.Playlist
        return copy(
            answer =
                if (answer is Answer.Playlist && answer.playlist == known?.playlist) known
                else answer,
            kind = if (hasNoPicture && kind == DownloadKind.Video) DownloadKind.Audio else kind,
            step =
                when {
                    // A post with several videos has no formats to choose from.
                    answer is Answer.Playlist && step == Step.Formats -> Step.Playlist
                    answer is Answer.Media && step == Step.Playlist && isAboutPlaylist ->
                        Step.Options

                    // The sheet shows everything there is to choose from.
                    answer is Answer.Images && (step == Step.Formats || step == Step.Playlist) ->
                        Step.Options

                    else -> step
                },
        )
    }

    private fun askForPlaylist(problem: TaskError? = null) {
        playlistQuestion?.cancel()
        val before = state.value.wholePlaylist
        mutableState.update { it.copy(wholePlaylist = Answer.Loading) }
        playlistQuestion = viewModelScope.launch {
            answer(wholePlaylist = true, problem, before) { answer ->
                mutableState.update {
                    it.copy(wholePlaylist = if (answer is Answer.Media) NO_PLAYLIST else answer)
                }
            }
        }
    }

    /**
     * @param problem what an update shall help against before it asks
     * @param before the answer that had this problem
     * @param show gets what there is to say in the meantime, and at last the answer
     */
    private suspend fun answer(
        wholePlaylist: Boolean,
        problem: TaskError?,
        before: Answer,
        show: (Answer) -> Unit,
    ) {
        var isNewest = false
        if (problem != null) {
            show(updating(problem))
            val failure = repairOf(problem.tool).update()
            // Without the program, the website has nothing else to say.
            if (failure != null && problem.remedy == Remedy.InstallComponent) {
                return show(before.with(Answer.Failed(failure)))
            }
            isNewest = failure == null
            show(Answer.Loading)
        }
        val versions = Tool.entries.associateWith { repairOf(it).version() }
        val answer = lookUp(wholePlaylist, isNewest)
        val failure = answer.problem
        if (failure == null || !failure.error.mayBeOutdated || problem != null) return show(answer)
        val error = failure.error
        val result =
            repairOf(error.tool).repair(versions.getValue(error.tool)) { show(updating(error)) }
        when (result) {
            ToolRepair.Result.Repaired -> {
                show(Answer.Loading)
                show(lookUp(wholePlaylist, isNewest = true))
            }

            ToolRepair.Result.NothingNewer -> show(answer.with(failure.copy(isNewest = true)))

            ToolRepair.Result.NotUpdated -> show(answer)
        }
    }

    private fun updating(error: TaskError): Answer {
        val isInUse = downloader.tasks.value.any { it.state.usesYtDlp }
        return Answer.Updating(error, isWaiting = isInUse && error.tool == Tool.YtDlp)
    }

    /** The music of a post is still there, whatever is wrong with its images. */
    private fun Answer.with(problem: Answer.Failed): Answer =
        if (this is Answer.Media) copy(withoutImages = problem) else problem

    private suspend fun lookUp(wholePlaylist: Boolean, isNewest: Boolean): Answer {
        val preferences = preferences(state.value.kind)
        val link = state.value.links.single()
        val result =
            if (wholePlaylist) lookup.lookUpPlaylist(link, preferences)
            else lookup.lookUp(link, preferences)
        return when (result) {
            is LinkLookup.Result.Media ->
                Answer.Media(
                    info = result.info,
                    lookedUpFor = preferences,
                    withoutImages = result.problem?.toAnswer(isNewest),
                )

            is LinkLookup.Result.Playlist -> Answer.Playlist(result.playlist)
            // Somebody may have chosen another type in the meantime.
            is LinkLookup.Result.Pictures -> Answer.Images.of(result.post, state.value.kind)
            is LinkLookup.Result.Failed -> result.toAnswer(isNewest)
        }
    }

    private fun LinkLookup.Result.Failed.toAnswer(isNewest: Boolean) =
        Answer.Failed(error, isNewest, log)

    /** Whether yt-dlp will take what it has suggested. The settings can have changed since then. */
    fun willTakeSuggestion(state: SheetState): Boolean {
        val answer = state.answer as? Answer.Media ?: return false
        return answer.lookedUpFor.choosesLike(preferences(state.kind), answer.info.isSoundOnly)
    }

    private fun preferences(kind: DownloadKind) =
        downloadSettings.preferences(kind.type ?: MediaType.Video)

    fun lookForSpace() {
        if (!isOver) viewModelScope.launch { mutableFreeSpace.value = measureSpace() }
    }

    /**
     * Whether there is too little room for what is chosen on the sheet. Nobody knows that before
     * the website has answered, and for playlists it does not say how large the videos are.
     */
    fun shortageOf(state: SheetState, free: FreeSpace): Shortage? {
        val link = state.links.firstOrNull()
        if (link == null || state.kind == Command) return null
        val preferences = preferences(state.kind)
        val tasks =
            when (val answer = state.answer) {
                is Answer.Media ->
                    listOf(answer.info.toTask(link, preferences, answer.lookedUpFor, emptyList()))

                is Answer.Images -> answer.toTasks(link, preferences)
                else -> return null
            }
        return tasks.shortage(free)
    }

    /** The same for what is picked on the page with the formats. */
    fun shortageOf(state: SheetState, choice: FormatChoice, free: FreeSpace): Shortage? =
        state.taskFor(choice)?.let(::listOf)?.shortage(free)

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
        if (state.value.answer !is Answer.Playlist && state.value.wholePlaylist == Answer.None) {
            askForPlaylist()
        }
    }

    fun showSignIn() {
        if (!isOver) mutableState.update { it.copy(step = Step.SignIn) }
    }

    /** The website may show more than before. */
    fun signedIn() = askAgain()

    fun showNetwork() {
        if (!isOver) mutableState.update { it.copy(step = Step.Network) }
    }

    private fun askAgain() {
        mutableState.update { it.copy(step = Step.Options, wholePlaylist = Answer.None) }
        ask()
    }

    /** From one of the pages back to where it was opened. */
    fun back() {
        if (isOver) return
        // Another proxy may lead to the website.
        if (state.value.step == Step.Network) return askAgain()
        if (state.value.replaces == null) mutableState.update { it.copy(step = Step.Options) }
        else close()
    }

    /** Only for what is about to begin. The settings stay as they are. */
    fun allow(consent: Consent) {
        if (isOver) return
        mutableState.update {
            when (consent) {
                Consent.MobileData -> it.copy(allowsMobileData = true)
                Consent.MeteredWifi -> it.copy(allowsMeteredWifi = true)
            }
        }
    }

    /** Downloads everything the way the settings say. It does not wait for an answer. */
    fun download() {
        if (!isOver) finish(newTasks(templates.value.orEmpty()))
    }

    /**
     * The same for somebody who does not want to be asked. But if some of it is on the phone or on
     * its way already, the sheet says so first.
     *
     * @return whether the downloads have started
     */
    suspend fun downloadAtOnce(links: List<String>): Boolean {
        stopAsking()
        val templates = commands.templates().first()
        val copies = history.copiesOf(links.map(::Wanted)).first()
        mutableState.value =
            SheetState(
                step = Step.Options,
                links = links,
                kind = firstKind(templates),
                copies = copies,
                underWay = typesUnderWay(links, downloader.tasks.value),
                opening = ++openings,
            )
        if (links.any { state.value.isSaved(it) || state.value.isUnderWay(it) }) {
            askIfUseful()
            return false
        }
        finish(newTasks(templates))
        // Nothing has to slide out.
        mutableState.update { it.copy(step = Step.Closed) }
        return true
    }

    private fun newTasks(templates: List<CommandTemplate>): List<Task> {
        val state = state.value
        if (state.kind == Command) {
            val template = templates.chosen(settings) ?: return emptyList()
            val job = Task.Job.Command(template, settings[Behavior.Incognito])
            return listOf(Task(state.links.joinToString("\n"), job))
        }
        val preferences = preferences(state.kind).againIf(state.hasCopy)
        // Only a single link can have an answer.
        val link = state.links.first()
        // Whoever is faster than the search for images shall not lose them. The task goes on with
        // it. If they have been mentioned, nobody has asked for them.
        val images = if (question?.isActive == true) null else emptyList<PostPart>()
        return when (val answer = state.answer) {
            is Answer.Media ->
                listOf(answer.info.toTask(link, preferences, answer.lookedUpFor, images))

            is Answer.Playlist ->
                state.chosenVideos?.let { answer.playlist.toTasks(it, preferences) }
                    ?: listOf(answer.playlist.toTask(link, preferences, images))

            is Answer.Images -> answer.toTasks(link, preferences)

            // The hint about it stands next to the link, and there it was left in the list.
            else ->
                state.links.map {
                    Task(it, Task.Job.Media(preferences.againIf(state.hasCopyOf(it))))
                }
        }
    }

    /** Everything that is chosen, as a single task if the link leads to all of it. */
    private fun Answer.Images.toTasks(link: String, preferences: DownloadPreferences): List<Task> {
        val (images, videos) = chosenParts.partition { it.type == MediaType.Image }
        fun fromPost(parts: List<PostPart>) =
            if (parts.isEmpty()) emptyList() else listOf(post.toTask(link, preferences, parts))
        return when (val source = fromYtDlp.takeIf { videos.isNotEmpty() }) {
            is Answer.Media ->
                listOf(source.info.toTask(link, preferences, source.lookedUpFor, images))

            is Answer.Playlist -> {
                val playlist = source.playlist
                val isWhole = playlist.isPost && videos.size == videos.first().siblings
                if (isWhole) listOf(playlist.toTask(link, preferences, images))
                else playlist.toTasks(videos.map { it.number }, preferences) + fromPost(images)
            }

            else -> fromPost(chosenParts)
        }
    }

    /** Downloads what was picked on the page with the formats. */
    fun download(choice: FormatChoice) = finish(listOfNotNull(state.value.taskFor(choice)))

    private fun SheetState.taskFor(choice: FormatChoice): Task? {
        val answer = answer as? Answer.Media ?: return null
        val preferences =
            downloadSettings.preferences(
                type = kind.type ?: MediaType.Video,
                withSubtitles = choice.hasSubtitles,
            )
        return answer.info.toTask(preferences.againIf(hasCopy), choice)
    }

    /** @param positions the chosen videos of a playlist, counted from 1 */
    fun download(positions: List<Int>) {
        val answer = state.value.playlist as? Answer.Playlist ?: return
        if (state.value.isAboutPlaylist && answer.playlist.isPost) {
            // All of its videos are one download, no matter where somebody has started it.
            choose { positions.toSet() }
            download()
        } else finish(answer.playlist.toTasks(positions, preferences(state.value.kind)))
    }

    /**
     * The archive of yt-dlp cannot tell a video from its music, so it would keep somebody from
     * getting the one who has the other. And whoever has seen that a file is there and wants
     * another one shall get it.
     */
    private fun DownloadPreferences.againIf(hasCopy: Boolean) =
        if (hasCopy) copy(again = true) else this

    private fun finish(tasks: List<Task>) {
        // The sheet needs a moment to slide out, and a second tap in that time does not count.
        if (tasks.isEmpty() || isOver) return
        val sheet = state.value
        downloader.enqueue(
            tasks.map {
                it.copy(
                    allowMobileData = sheet.allowsMobileData,
                    allowMeteredWifi = sheet.allowsMeteredWifi,
                )
            },
        )
        sheet.replaces?.let { downloader.removeStopped(setOf(it)) }
        settings[Memory.LastType] = state.value.chosenKind
        settings[Memory.SavedLinks] -= state.value.links.toSet()
        done(hasDownloads = true)
    }

    fun saveForLater() {
        if (isOver) return
        settings[Memory.SavedLinks] = (settings[Memory.SavedLinks] + state.value.links).distinct()
        done(hasDownloads = false)
    }

    private fun done(hasDownloads: Boolean) {
        stopAsking()
        mutableState.update { it.copy(isDone = true, hasDownloads = hasDownloads) }
    }

    fun close() {
        stopAsking()
        mutableState.value = SheetState()
    }

    /** Somebody has turned the phone while the sheet was sliding out. */
    fun forgetIfDone() {
        if (state.value.isDone) close()
    }

    private companion object {
        const val LINKS = "links"
        const val IS_EDITING = "isEditing"
        const val OPENING = "opening"

        /** yt-dlp leaves out a playlist that it cannot find and takes the video alone. */
        val NO_PLAYLIST =
            Answer.Failed(
                TaskError(
                    category = ErrorCategory.Unavailable,
                    message = "yt-dlp has found the video, but not the playlist around it.",
                    step = TaskError.Step.LookUp,
                ),
            )
    }
}

/** The template that was used last, as long as it is there. */
fun List<CommandTemplate>.chosen(settings: Settings): CommandTemplate? =
    find { it.id == settings[Behavior.Template] } ?: firstOrNull()
