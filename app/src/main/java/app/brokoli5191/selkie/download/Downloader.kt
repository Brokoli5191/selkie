package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.isAboutPython
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.storage.FreeSpace
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The queue, and the only place that starts and stops downloads.
 *
 * [tasks] changes when a task comes, goes or gets another state, a few times per download.
 * [progress] changes several times a second. They are separate because most of the app, above all
 * [TaskStore], has no interest in the latter.
 *
 * @param mobileDataAllowed the setting for all tasks
 * @param isHeld while true, no new task is started
 * @param repairOf for tasks that fail because one of the programs is too old, or not there at all
 * @param isSettingUp whether the programs are being unpacked, so that nothing can begin
 * @param spaceMeter for the time when the phone is full. Without one, tasks fail then.
 */
class Downloader(
    private val scope: CoroutineScope,
    private val runner: TaskRunner,
    private val store: TaskStore,
    private val networks: Flow<NetworkState>,
    private val mobileDataAllowed: Flow<Boolean>,
    private val isHeld: Flow<Boolean>,
    private val repairOf: (Tool) -> ToolRepair,
    private val isSettingUp: Flow<Boolean> = flowOf(false),
    private val spaceMeter: SpaceMeter = SpaceMeter { _, _ -> Space(FreeSpace.Unknown) },
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    // Everything about jobs and networks happens here, one thing at a time.
    private val queue = dispatcher.limitedParallelism(1)
    private val jobs = mutableMapOf<String, Job>()
    private val endedJobs = MutableStateFlow(0)

    private var latestNetwork = NetworkState.Offline
    private val networkChanges = MutableStateFlow(0)
    private val network = MutableStateFlow<NetworkState?>(null)

    /** Null until somebody has looked, and again as soon as one of the tasks has changed it. */
    private val space = MutableStateFlow<Space?>(null)
    private val spaceQuestions = MutableStateFlow(0)

    private val mutableTasks = MutableStateFlow(emptyList<Task>())
    private val mutableProgress = MutableStateFlow(emptyMap<String, Progress>())

    private val hasRead = CompletableDeferred<Set<String>>()
    private val earlyChanges = mutableListOf<(List<Task>) -> List<Task>>()

    /**
     * In the order in which they were added. Those of the last session are missing in the first
     * moment, see [awaitTasks].
     */
    val tasks: StateFlow<List<Task>> = mutableTasks.asStateFlow()

    /** By the ID of the task, only for those that are running. */
    val progress: StateFlow<Map<String, Progress>> = mutableProgress.asStateFlow()

    init {
        scope.launch(queue) { watchNetworks() }
        scope.launch(queue) { schedule() }
        scope.launch(queue) { watchSetup() }
        scope.launch(queue) { watchSpace() }
        scope.launch(queue) { watchBreaks() }
        // Not in the queue, which shall not wait until a file is read or written.
        scope.launch(dispatcher) { save(read()) }
    }

    /**
     * Waits until the tasks of the last session are among [tasks]. Before that, nobody can say that
     * something is not in the queue.
     *
     * @return the IDs of those that were still active when that session ended
     */
    suspend fun awaitTasks(): Set<String> = hasRead.await()

    fun enqueue(vararg tasks: Task) = enqueue(tasks.asList())

    fun enqueue(tasks: List<Task>) = update { it + tasks }

    /** Stops a task and keeps what it has downloaded so far. Of a live stream, that gets saved. */
    fun cancel(id: String) = change(id) { it.canceled() }

    fun cancelAll() = update { tasks -> tasks.map { it.canceled() } }

    private fun Task.canceled(): Task =
        when {
            !state.isActive -> this
            // What there is of a stopped recording is about to be saved, as long as there is room.
            recording == Task.Recording.Stopped && state !is TaskState.WaitingForSpace -> this
            // The runner notices it. If there is none at the moment, it needs one.
            isRecording ->
                copy(
                    state = if (state.usesYtDlp) state else TaskState.Queued,
                    recording = Task.Recording.Stopped,
                )

            else -> copy(state = TaskState.Canceled(progress.value[id]?.fraction))
        }

    /** Starts a stopped task again. It continues where it was. */
    fun restart(id: String) = change(id) { if (it.state.isStopped) it.startedAgain() else it }

    /** The same for several. Those that were added first begin. */
    fun restartAll(tasks: List<Task>) = restartAll(tasks.mapTo(mutableSetOf(), Task::id))

    fun restartAll(ids: Set<String>) = restartIf { it.id in ids }

    /** The same for all that have ended together with the app. */
    fun restartInterrupted() = restartIf { it.state.wasInterrupted }

    private fun restartIf(isMeant: (Task) -> Boolean) = update { tasks ->
        tasks.map { if (it.state.isStopped && isMeant(it)) it.startedAgain() else it }
    }

    /** The same for a task that was skipped because the archive knows it already. */
    fun restartInSpiteOfArchive(id: String) =
        change(id) {
            if (!it.state.isStopped) return@change it
            val job =
                when (val job = it.job) {
                    is Task.Job.Media -> job.inSpiteOfArchive()
                    is Task.Job.Command -> job.copy(again = true)
                    is Task.Job.Post -> return@change it
                }
            it.startedAgain().copy(job = job)
        }

    /**
     * Does not let a task wait any longer for its website, or lets one begin although there seems
     * to be no room for it. It keeps its place in the queue.
     */
    fun tryNow(id: String) =
        change(id) {
            val goesFirst = it.websiteBreak != null
            when {
                it.state.isPausing ->
                    it.copy(state = TaskState.Queued, pauses = 0, isTrying = goesFirst)

                it.state is TaskState.WaitingForSpace ->
                    it.copy(state = TaskState.Queued, ignoresSpace = true, isTrying = goesFirst)

                it.isHeldBack -> it.copy(isTrying = true)
                else -> it
            }
        }

    /** Somebody may have made room, so tasks that wait for it do not have to wait any longer. */
    fun lookForSpace() = spaceQuestions.update { it + 1 }

    private fun Task.startedAgain(): Task {
        (state as? TaskState.Failed)?.let { allowUnpackingFor(it.error) }
        return withNewChances()
            .copy(
                state = TaskState.Queued,
                queuedAt = now(),
                wasRepaired = false,
                pauses = 0,
                ignoresSpace = false,
            )
    }

    /** Otherwise, whoever tries again would only get the same error once more. */
    private fun allowUnpackingFor(error: TaskError) {
        if (error.category.isAboutPython) repairOf(error.tool).allowUnpacking()
    }

    /** Gets the newest version of what a failed task needs, and starts it again. */
    fun updateAndRestart(id: String) =
        change(id) {
            val state = it.state
            if (state !is TaskState.Failed) return@change it
            allowUnpackingFor(state.error)
            it.copy(state = wantedUpdate(state.error))
        }

    private fun wantedUpdate(error: TaskError) = TaskState.Updating(error, isWanted = true)

    /** Lets a single task use a network although the settings forbid it. */
    fun allow(id: String, consent: Consent) = change(id) { it.allowing(consent) }

    /** The same for all that wait for Wi-Fi right now. Whatever comes later waits again. */
    fun allowForAll(consent: Consent) = update { tasks ->
        tasks.map { if (it.state.isWaitingForWifi) it.allowing(consent) else it }
    }

    /** Takes a task out of the list. Finished files stay, unfinished ones are deleted. */
    fun remove(id: String) = removeAll { it.id == id }

    /**
     * The same for several that have stopped. Whatever goes on by now stays, and so does a live
     * stream that is not saved yet: nobody can get that a second time.
     */
    fun removeStopped(ids: Set<String>) = removeAll {
        it.id in ids && it.state.isStopped && !it.hasUnsavedRecording
    }

    private fun removeAll(isMeant: (Task) -> Boolean) {
        var removed = emptyList<Task>()
        update { tasks ->
            val (leaving, staying) = tasks.partition(isMeant)
            removed = leaving
            staying
        }
        val leaving = removed
        // Before the list is there, nothing runs, and the start of the app deletes files without a
        // task.
        if (leaving.isEmpty()) return
        scope.launch(queue) {
            for (task in leaving) {
                jobs[task.id]?.cancelAndJoin()
                runCatching { runner.cleanUp(task) }
            }
            measureAgain()
        }
    }

    /**
     * Frees the space that stopped tasks take. They stay in the list and begin anew as soon as
     * somebody wants to go on with them. Nothing starts while their files are being deleted.
     *
     * @param deleteAllBut deletes the files of all tasks but those whose IDs it gets
     * @return the freed space in bytes
     */
    suspend fun startOver(deleteAllBut: (() -> Set<String>) -> Long): Long {
        awaitTasks()
        return withContext(queue) {
            // The programs of a task that was canceled just now may need a moment to end.
            val ending = tasks.value.filter(Task::canStartOver).mapNotNull { jobs[it.id] }
            withTimeoutOrNull(ENDING) { ending.joinAll() }
            val before = spaceMeter.measure(tasks.value.filter(Task::canStartOver), wanted = 0)
            var emptied = emptySet<String>()
            val freed = deleteAllBut {
                val (stopped, others) =
                    tasks.value.partition { it.canStartOver && jobs[it.id]?.isCompleted != false }
                emptied = stopped.mapTo(mutableSetOf(), Task::id)
                others.mapTo(mutableSetOf(), Task::id)
            }
            update { all ->
                all.map { if (it.id in emptied) it.withoutFiles(before.keptOf(it)) else it }
            }
            measureAgain()
            freed
        }
    }

    /** @param kept what there was of it */
    private fun Task.withoutFiles(kept: Kept): Task {
        val state = state
        val job = job
        return copy(
            // Whoever goes on with it does not go on where it was.
            state = if (state is TaskState.Canceled) state.copy(fraction = null) else state,
            job =
                // yt-dlp has written into its archive that there is nothing more to do for them.
                if (kept.finished > 0 && job is Task.Job.Media) job.inSpiteOfArchive() else job,
        )
    }

    private fun Task.Job.Media.inSpiteOfArchive() =
        copy(preferences = preferences.copy(again = true))

    private fun change(id: String, transform: (Task) -> Task) = update { tasks ->
        tasks.map { if (it.id == id) transform(it) else it }
    }

    /** What comes before the tasks of the last session are there happens right after that. */
    private fun update(change: (List<Task>) -> List<Task>) {
        synchronized(earlyChanges) {
            if (!hasRead.isCompleted) {
                earlyChanges += change
                return
            }
        }
        mutableTasks.update(change)
    }

    /** Returns what is in the file. */
    private fun read(): List<Task> {
        val stored = store.load()
        synchronized(earlyChanges) {
            val tasks = stored.unfinished().map { it.afterRestart() }
            mutableTasks.value = earlyChanges.fold(tasks) { all, change -> change(all) }
            earlyChanges.clear()
            hasRead.complete(
                stored.filter { it.state.isActive }.mapTo(mutableSetOf(), Task::id),
            )
        }
        return stored
    }

    private suspend fun watchNetworks() = networks.collectLatest {
        latestNetwork = it
        networkChanges.value++
        // Changing from Wi-Fi to mobile data can take a moment, and yt-dlp gets over that.
        if (!it.isConnected && network.value != null) delay(INTERRUPTION)
        network.value = it
    }

    /** Says at every download that has not begun yet why that takes longer than usual. */
    private suspend fun watchSetup() = isSettingUp.collectLatest { isSettingUp ->
        val (from, to) = if (isSettingUp) Progress() to SETTING_UP else SETTING_UP to Progress()
        tasks.collect { all ->
            val running = all.filter { it.state.isRunning }.map(Task::id)
            mutableProgress.update { known ->
                known + running.filter { (known[it] ?: Progress()) == from }.associateWith { to }
            }
        }
    }

    /**
     * Nobody says when there is room again. So this looks from time to time, but only as long as
     * somebody waits for it. And it looks whenever one more wants to have a share.
     */
    private suspend fun watchSpace() {
        val sharers =
            tasks
                .map { all ->
                    val active =
                        if (all.needSpace) all.filter { it.state.isActive } else emptyList()
                    active.map(Task::id)
                }
                .distinctUntilChanged()
        combine(sharers, spaceQuestions) { ids, _ -> ids }
            .collectLatest { ids ->
                while (ids.isNotEmpty()) {
                    space.value = measure(wanted = tasks.value.leastSpaceToGoOn())
                    delay(SPACE_CHECK)
                }
            }
    }

    private suspend fun measure(wanted: Long = 0): Space =
        spaceMeter.measure(tasks.value.filter { it.state.isActive }, wanted)

    /** The files of a task have changed, and with them all numbers. */
    private fun measureAgain() {
        space.value = null
        lookForSpace()
    }

    /** Lets a download go first as soon as a break is over. */
    private suspend fun watchBreaks() =
        tasks
            .map { it.nextEndOfBreak(now()) }
            .distinctUntilChanged()
            .collectLatest { end ->
                while (end != null && now() < end) {
                    // Somebody can change the clock in the meantime.
                    delay((end - now()).milliseconds.coerceAtMost(1.minutes))
                    val network = network.value ?: continue
                    mutableTasks.update { it.withBreaks(now(), network) }
                }
            }

    private suspend fun schedule() {
        val changes =
            combine(tasks, endedJobs, space) { tasks, ended, space -> Triple(tasks, ended, space) }
        val processing =
            progress
                .map { all -> all.filterValues { it.stage == Progress.Stage.Processing }.keys }
                .distinctUntilChanged()
        combine(
                changes,
                network.filterNotNull(),
                mobileDataAllowed.distinctUntilChanged(),
                isHeld.distinctUntilChanged(),
                processing,
            ) { _, network, mobileDataAllowed, isHeld, processing ->
                Situation(network, mobileDataAllowed, isHeld, processing)
            }
            .conflate()
            .collect(::arrange)
    }

    private class Situation(
        val network: NetworkState,
        val mobileDataAllowed: Boolean,
        val isHeld: Boolean,
        /** Tasks that do not need the network any more. */
        val processing: Set<String>,
    )

    private fun arrange(situation: Situation) {
        mutableTasks.update { tasks ->
            val isBusy = tasks.any { it.state.usesYtDlp }
            tasks
                .map { it.adaptedTo(situation) }
                .let { adapted -> space.value?.let { adapted.sharing(it) } ?: adapted }
                // Whoever has room again may still have to wait for a network.
                .map { it.adaptedTo(situation).waitingFor(isBusy) }
                .withBreaks(now(), situation.network)
        }

        val tasks = mutableTasks.value
        val running = tasks.filter { it.state.isRunning }.mapTo(mutableSetOf(), Task::id)
        val waiting =
            tasks
                .filter { it.state is TaskState.Updating || it.state.isPausing }
                .associateBy(Task::id)
        jobs.forEach { (id, job) -> if (id !in running && id !in waiting) job.cancel() }
        (waiting - jobs.keys).values.forEach { task ->
            launchFor(task) { if (task.state.isPausing) pause(task) else updateFor(task) }
        }

        if (situation.isHeld || isLookingForSpace) return
        // A canceled job still counts, its programs may need a moment to end. One that waits has
        // none, and for a new yt-dlp that can take hours if a recording is running.
        val free = MAX_RUNNING - jobs.keys.count { it !in waiting }
        tasks
            .filter { it.state == TaskState.Queued && !it.isHeldBack && it.id !in jobs }
            .sortedWith(turns)
            .take(free.coerceAtLeast(0))
            .forEach(::start)
    }

    /** The next one would only run into the same wall. It takes no more than a moment. */
    private val isLookingForSpace: Boolean
        get() = space.value == null && tasks.value.needSpace

    private fun Task.adaptedTo(situation: Situation): Task {
        // What there is of a live stream can be saved without any network.
        if (!state.isActive || recording == Task.Recording.Stopped) return this
        if (state is TaskState.WaitingForSpace) return this
        val obstacle =
            situation.network.obstacle(
                allowsMobileData = situation.mobileDataAllowed || allowMobileData,
                allowsMeteredWifi = allowMeteredWifi,
            )
        val update =
            when (state) {
                // What Selkie does by itself follows other rules, for example for mobile data.
                is TaskState.Updating -> state.error.takeIf { state.isWanted }
                is TaskState.WaitingForNetwork -> state.update
                else -> null
            }
        return when {
            obstacle != null ->
                if (state.isRunning && id in situation.processing) this
                else copy(state = TaskState.WaitingForNetwork(obstacle, update))

            // A pause ends by itself.
            state !is TaskState.WaitingForNetwork || state.isPausing -> this
            update != null -> copy(state = wantedUpdate(update))
            else -> copy(state = TaskState.Queued)
        }
    }

    /**
     * The new yt-dlp can only take the place of the old one when nobody uses that any more. Two
     * versions of gallery-dl can stand next to each other.
     */
    private fun Task.waitingFor(isBusy: Boolean): Task {
        val state = state
        if (state !is TaskState.Updating) return this
        val isWaiting = isBusy && state.error.tool == Tool.YtDlp
        return if (state.isWaiting == isWaiting) this
        else copy(state = state.copy(isWaiting = isWaiting))
    }

    private fun start(task: Task) {
        val isKnown =
            task.job !is Task.Job.Media ||
                task.info.streams.isNotEmpty() ||
                task.info.parts.isNotEmpty()
        change(task.id) {
            // It may have been canceled in this very moment.
            if (it.state != TaskState.Queued) it
            else it.copy(state = if (isKnown) TaskState.Downloading else TaskState.LookingUp)
        }
        launchFor(task) {
            val networkAtStart = networkChanges.value
            val versionsAtStart = Tool.entries.associateWith { repairOf(it).version() }
            val updates = Updates(task.id)
            val result = run(task, updates)
            if (result.isOutdated && !task.wasRepaired) {
                val error = (result as TaskRunner.Result.Failed).error
                giveSecondChance(task.id, error, versionsAtStart.getValue(error.tool))
                return@launchFor
            }
            space.value = null
            if (giveBreak(task.id, result)) return@launchFor
            val isInterrupted = result.isNetworkProblem && hasLostNetwork(networkAtStart)
            // If the connection is gone, the task has to wait for it from now on.
            if (isInterrupted) network.value = latestNetwork
            val untilThereIsRoom = if (result.isFullStorage) afterFullStorage(task.id) else null
            change(task.id) {
                val wasStoppedTooLate =
                    it.recording == Task.Recording.Stopped &&
                        it.recording != task.recording &&
                        !updates.hasToldOfStop
                when {
                    // The files are in their place, even if somebody pressed "Cancel" just now.
                    result is TaskRunner.Result.Completed -> it.after(result)
                    !it.state.isRunning -> it
                    isInterrupted -> it.copy(state = TaskState.Queued)
                    // The runner was done with it by then, so it has to save what there is.
                    wasStoppedTooLate -> it.copy(state = TaskState.Queued)
                    result.isNetworkProblem && it.pauses < PAUSES.size -> it.copy(state = PAUSE)
                    untilThereIsRoom != null ->
                        it.copy(state = untilThereIsRoom, ignoresSpace = false)

                    else -> it.after(result)
                }
            }
        }
    }

    private fun launchFor(task: Task, work: suspend CoroutineScope.() -> Unit) {
        val job = scope.launch(queue, block = work)
        jobs[task.id] = job
        // Not in a finally block, that would be skipped if the job is canceled before it begins.
        job.invokeOnCompletion {
            scope.launch(queue) {
                jobs -= task.id
                mutableProgress.update { it - task.id }
                endedJobs.update { it + 1 }
                measureAgain()
            }
        }
    }

    /** Lets a task try again if there is a version by now that may understand the website. */
    private suspend fun giveSecondChance(id: String, error: TaskError, failedVersion: String) {
        val result =
            repairOf(error.tool).repair(failedVersion) {
                change(id) {
                    if (it.state.isRunning) it.copy(state = TaskState.Updating(error)) else it
                }
            }
        change(id) {
            when {
                !it.state.isRunning -> it
                result == ToolRepair.Result.Repaired ->
                    it.copy(state = TaskState.Queued, wasRepaired = true)

                else ->
                    it.copy(
                        state = TaskState.Failed(error),
                        wasRepaired = result == ToolRepair.Result.NothingNewer,
                    )
            }
        }
    }

    /** The user has asked for it, so the task gets another chance even if there is no update. */
    private suspend fun updateFor(task: Task) {
        val error = (task.state as TaskState.Updating).error
        val problem = repairOf(error.tool).update()
        change(task.id) {
            when {
                it.state !is TaskState.Updating -> it
                // Without the program, there is nothing to try again with.
                problem != null && error.remedy == Remedy.InstallComponent ->
                    it.copy(state = TaskState.Failed(problem))

                else -> it.startedAgain().copy(wasRepaired = problem == null)
            }
        }
    }

    /**
     * Gives a website the break that it has asked for. Everything that needs it waits.
     *
     * @return false if it has not asked for one, or if the task has to wait on its own
     */
    private fun giveBreak(id: String, result: TaskRunner.Result): Boolean {
        val error = (result as? TaskRunner.Result.Failed)?.error?.takeIf { it.asksForBreak }
        val task = tasks.value.firstOrNull { it.id == id }
        if (error == null || task == null) return false
        val website = task.websiteToSpare ?: return false
        update { it.afterRefusal(id, website, error, now(), network.value?.id ?: 0) }
        return true
    }

    /**
     * Gives the website or the router some time. If the phone changes the network, that is over,
     * because the other one may get through.
     */
    private suspend fun pause(task: Task) {
        val before = networkChanges.value
        withTimeoutOrNull(PAUSES[task.pauses]) {
            networkChanges.first { it != before && latestNetwork.isConnected }
        }
        change(task.id) {
            if (it.state.isPausing) it.copy(state = TaskState.Queued, pauses = it.pauses + 1)
            else it
        }
    }

    /**
     * What a task does that has run out of space: it waits, or it goes on right away if Android
     * could make some. Null if there is enough, because then it is something else.
     */
    private suspend fun afterFullStorage(id: String): TaskState? {
        val task = tasks.value.firstOrNull { it.id == id } ?: return null
        val waiting = task.waitingAfterFullStorage(measure()) ?: return null
        if (waiting.isOnCard) return waiting
        val space = measure(wanted = waiting.needed)
        return if (space.free.phone >= waiting.needed) TaskState.Queued else waiting
    }

    private val TaskRunner.Result.isFullStorage: Boolean
        get() =
            this is TaskRunner.Result.Failed &&
                error.category == ErrorCategory.StorageFull &&
                // A program that cannot be installed is needed by all, and the row says so.
                error.step != TaskError.Step.Install

    private val TaskRunner.Result.isOutdated: Boolean
        get() = this is TaskRunner.Result.Failed && error.mayBeOutdated

    // A proxy at home answers again as soon as the phone is there.
    private val TaskRunner.Result.isNetworkProblem: Boolean
        get() =
            this is TaskRunner.Result.Failed &&
                (error.category == ErrorCategory.Network ||
                    error.category == ErrorCategory.ProxyUnreachable)

    /**
     * Whether the phone itself is the reason for a problem with the network. If not, it is the
     * website or the router, and trying again at once does not help.
     *
     * @param before [networkChanges] when the task began
     */
    private suspend fun hasLostNetwork(before: Int): Boolean {
        if (!latestNetwork.isConnected) return true
        // The program can notice it a little earlier than Android.
        return withTimeoutOrNull(NOTICE) { networkChanges.first { it != before } } != null
    }

    private suspend fun run(task: Task, updates: Updates): TaskRunner.Result =
        try {
            coroutineScope {
                val watch = launch { updates.noticeSilence() }
                runner.run(task, updates).also { watch.cancel() }
            }
        } catch (e: Exception) {
            // Asking the job, because a timeout looks the same as being canceled.
            currentCoroutineContext().ensureActive()
            val state = tasks.value.firstOrNull { it.id == task.id }?.state
            val step =
                if (state == TaskState.LookingUp) TaskError.Step.LookUp else TaskError.Step.Download
            TaskRunner.Result.Failed(TaskError.of(e, step))
        }

    private fun Task.after(result: TaskRunner.Result): Task =
        when (result) {
            is TaskRunner.Result.Completed ->
                copy(
                    state = TaskState.Completed(result.files, result.missing, result.size),
                    finishedAt = System.currentTimeMillis(),
                )

            is TaskRunner.Result.Failed -> copy(state = TaskState.Failed(result.error))
            // Whoever goes on with it begins anew.
            TaskRunner.Result.Nothing -> copy(state = TaskState.Canceled(), recording = null)
        }

    private inner class Updates(private val id: String) : TaskRunner.Updates {
        @Volatile
        var hasToldOfStop = false
            private set

        override fun found(info: MediaInfo, images: List<PostPart>?) =
            change(id) {
                if (!it.state.isRunning) it
                else {
                    val job = (it.job as? Task.Job.Media)?.copy(images = images) ?: it.job
                    val recording =
                        when {
                            it.recording == Task.Recording.Stopped -> it.recording
                            info.isLive -> Task.Recording.Running
                            else -> null
                        }
                    it.copy(
                        state = TaskState.Downloading,
                        info = info,
                        job = job,
                        recording = recording,
                    )
                }
            }

        @Volatile private var hasBegun = false
        private val numbers = SteadyNumbers()
        private val news = MutableStateFlow(0)

        override fun progress(progress: Progress) {
            val shown = numbers.steady(progress)
            mutableProgress.update { it + (id to shown) }
            news.update { it + 1 }
            if (hasBegun || !progress.hasBegun) return
            hasBegun = true
            update { it.afterGettingThrough(id) }
        }

        /** The programs only say something when something arrives. */
        suspend fun noticeSilence() {
            news.collectLatest {
                delay(SILENCE)
                mutableProgress.update { all ->
                    all[id]?.let { all + (id to numbers.stalled(it)) } ?: all
                }
            }
        }

        override suspend fun awaitStop() {
            tasks.first { all ->
                all.any { it.id == id && it.recording == Task.Recording.Stopped }
            }
            hasToldOfStop = true
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun save(stored: List<Task>) {
        var saved = stored
        while (true) {
            tasks.first { it.unfinished() != saved }
            // Changes often come together. But if there is no end to them, it does not wait for it.
            withTimeoutOrNull(MAX_SAVE_DELAY) {
                tasks.debounce { if (it.hasEnded(saved)) Duration.ZERO else SAVE_DELAY }.first()
            }
            val latest = tasks.value.unfinished()
            if (runCatching { store.save(latest) }.isSuccess) {
                saved = latest
            } else {
                // The phone may be full, and that can end without any change in the queue.
                withTimeoutOrNull(SAVE_RETRY) { tasks.first { it.unfinished() != latest } }
            }
        }
    }

    private fun List<Task>.unfinished() = filterNot { it.isOver }

    /**
     * Whether nothing of it is needed at the next start. What is done is in the history, and what
     * was private leaves no trace, also if it has failed or somebody has stopped it. Two things
     * stay: what Android has ended in the middle, and a live stream that could not be saved yet,
     * because nobody gets it a second time.
     */
    private val Task.isOver: Boolean
        get() =
            state is TaskState.Completed ||
                isPrivate && state.isStopped && !state.wasInterrupted && !hasUnsavedRecording

    /**
     * Whether one of the [saved] tasks is over by now. Android can end the app at any time once
     * nothing is running any more, and nobody shall be asked to go on with what is there already.
     */
    private fun List<Task>.hasEnded(saved: List<Task>): Boolean {
        val unfinished = saved.mapTo(mutableSetOf(), Task::id)
        return any { it.isOver && it.id in unfinished }
    }

    /**
     * What was running or about to run does not start by itself: it may be the reason why the app
     * is not there any more, or the user has closed it on purpose. A task that waits for a network
     * or for space or for a website is different, it was told to wait.
     */
    private fun Task.afterRestart(): Task {
        val state = state
        val isToldToWait = websiteBreak?.isOver == false
        return when {
            state is TaskState.Updating -> copy(state = TaskState.Failed(state.error))
            state.isRunning || state == TaskState.Queued && !isToldToWait ->
                copy(state = TaskState.Canceled(isInterrupted = true))

            // Somebody may have installed Selkie again since then, as the error says.
            state is TaskState.Failed &&
                state.error.category == ErrorCategory.PythonStillDoesNotStart -> {
                val error = state.error.copy(category = ErrorCategory.PythonDoesNotStart)
                copy(state = TaskState.Failed(error))
            }

            // Who goes first is decided anew.
            else -> copy(isTrying = false)
        }
    }

    companion object {
        const val MAX_RUNNING = 3
        private val SAVE_DELAY = 500.milliseconds
        private val MAX_SAVE_DELAY = 5.seconds
        private val SAVE_RETRY = 30.seconds
        private val INTERRUPTION = 3.seconds
        private val NOTICE = 1.seconds
        private val SPACE_CHECK = 1.minutes
        private val ENDING = 10.seconds
        private val SILENCE = 5.seconds

        /** How long a website that does not answer is left alone, every time that happens. */
        private val PAUSES = listOf(1.minutes, 5.minutes, 15.minutes)
        private val PAUSE = TaskState.WaitingForNetwork(TaskState.Reason.NoAnswer)
        private val SETTING_UP = Progress(Progress.Stage.SettingUp)
    }
}
