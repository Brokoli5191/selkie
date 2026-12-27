package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.NetworkState
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The queue, and the only place that starts and stops downloads.
 *
 * [tasks] changes when a task comes, goes or gets another state, a few times per download.
 * [progress] changes several times a second. They are separate because most of the app, above all
 * [TaskStore], has no interest in the latter.
 *
 * @param mobileDataAllowed the setting for all tasks
 * @param isHeld while true, no new task is started
 */
class Downloader(
    private val scope: CoroutineScope,
    private val runner: TaskRunner,
    private val store: TaskStore,
    private val networks: Flow<NetworkState>,
    private val mobileDataAllowed: Flow<Boolean>,
    private val isHeld: Flow<Boolean>,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    // Everything about jobs and networks happens here, one thing at a time.
    private val queue = dispatcher.limitedParallelism(1)
    private val jobs = mutableMapOf<String, Job>()
    private val endedJobs = MutableStateFlow(0)

    private var latestNetwork = NetworkState.Offline
    private var networkChanges = 0
    private val network = MutableStateFlow<NetworkState?>(null)

    private val storedTasks = store.load()
    private val mutableTasks = MutableStateFlow(storedTasks.map { it.afterRestart() })
    private val mutableProgress = MutableStateFlow(emptyMap<String, Progress>())

    /** In the order in which they were added. */
    val tasks: StateFlow<List<Task>> = mutableTasks.asStateFlow()

    /** By the ID of the task, only for those that are running. */
    val progress: StateFlow<Map<String, Progress>> = mutableProgress.asStateFlow()

    init {
        scope.launch(queue) { watchNetworks() }
        scope.launch(queue) { schedule() }
        scope.launch(queue) { save() }
    }

    fun enqueue(vararg tasks: Task) = enqueue(tasks.asList())

    fun enqueue(tasks: List<Task>) = mutableTasks.update { it + tasks }

    /** Stops a task and keeps what it has downloaded so far. */
    fun cancel(id: String) =
        change(id) {
            if (it.state.isActive) it.copy(state = TaskState.Canceled(progress.value[id]?.fraction))
            else it
        }

    /** Starts a stopped task again. It continues where it was. */
    fun restart(id: String) =
        change(id) {
            if (it.state.isStopped) it.copy(state = TaskState.Queued, queuedAt = now()) else it
        }

    /** Lets a single task use mobile data although the settings forbid it. */
    fun allowMobileData(id: String) = change(id) { it.copy(allowMobileData = true) }

    /** Takes a task out of the list. Finished files stay, unfinished ones are deleted. */
    fun remove(id: String) {
        val task = tasks.value.firstOrNull { it.id == id } ?: return
        mutableTasks.update { tasks -> tasks.filterNot { it.id == id } }
        scope.launch(queue) {
            jobs[id]?.cancelAndJoin()
            runCatching { runner.cleanUp(task) }
        }
    }

    private fun change(id: String, transform: (Task) -> Task) = mutableTasks.update { tasks ->
        tasks.map { if (it.id == id) transform(it) else it }
    }

    private suspend fun watchNetworks() = networks.collectLatest {
        latestNetwork = it
        networkChanges++
        // Changing from Wi-Fi to mobile data can take a moment, and yt-dlp gets over that.
        if (!it.isConnected && network.value != null) delay(INTERRUPTION)
        network.value = it
    }

    private suspend fun schedule() {
        val changes = combine(tasks, endedJobs) { tasks, ended -> tasks to ended }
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
        mutableTasks.update { tasks -> tasks.map { it.adaptedTo(situation) } }

        val tasks = mutableTasks.value
        val running = tasks.filter { it.state.isRunning }.mapTo(mutableSetOf(), Task::id)
        jobs.forEach { (id, job) -> if (id !in running) job.cancel() }

        if (situation.isHeld) return
        // A canceled job still counts, its programs may need a moment to end.
        val free = MAX_RUNNING - jobs.size
        tasks
            .filter { it.state == TaskState.Queued && it.id !in jobs }
            .sortedBy(Task::queuedAt)
            .take(free.coerceAtLeast(0))
            .forEach(::start)
    }

    private fun Task.adaptedTo(situation: Situation): Task {
        if (!state.isActive) return this
        val network = situation.network
        val obstacle =
            when {
                !network.isConnected -> TaskState.Reason.Offline
                !network.isMetered || situation.mobileDataAllowed || allowMobileData -> null
                else -> TaskState.Reason.MobileData
            }
        return when {
            obstacle == null ->
                if (state is TaskState.WaitingForNetwork) copy(state = TaskState.Queued) else this

            state.isRunning && id in situation.processing -> this
            else -> copy(state = TaskState.WaitingForNetwork(obstacle))
        }
    }

    private fun start(task: Task) {
        val isKnown = task.info.streams.isNotEmpty() || task.job is Task.Job.Command
        change(task.id) {
            // It may have been canceled in this very moment.
            if (it.state != TaskState.Queued) it
            else it.copy(state = if (isKnown) TaskState.Downloading else TaskState.LookingUp)
        }
        val job =
            scope.launch(queue) {
                val networkChangesAtStart = networkChanges
                val result = run(task)
                val isInterrupted =
                    result is TaskRunner.Result.Failed &&
                        result.error.category == ErrorCategory.Network &&
                        networkChanges != networkChangesAtStart
                // If the connection is gone, the task has to wait for it from now on.
                if (isInterrupted) network.value = latestNetwork
                change(task.id) {
                    when {
                        !it.state.isRunning -> it
                        isInterrupted -> it.copy(state = TaskState.Queued)
                        else -> it.copy(state = result.toState())
                    }
                }
            }
        jobs[task.id] = job
        // Not in a finally block, that would be skipped if the job is canceled before it begins.
        job.invokeOnCompletion {
            scope.launch(queue) {
                jobs -= task.id
                mutableProgress.update { it - task.id }
                endedJobs.update { it + 1 }
            }
        }
    }

    private suspend fun run(task: Task): TaskRunner.Result =
        try {
            runner.run(task, Updates(task.id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val state = tasks.value.firstOrNull { it.id == task.id }?.state
            val step =
                if (state == TaskState.LookingUp) TaskError.Step.LookUp else TaskError.Step.Download
            TaskRunner.Result.Failed(TaskError.of(ErrorCategory.Unknown, e.toString(), step))
        }

    private fun TaskRunner.Result.toState(): TaskState =
        when (this) {
            is TaskRunner.Result.Completed -> TaskState.Completed(files)
            is TaskRunner.Result.Failed -> TaskState.Failed(error)
        }

    private inner class Updates(private val id: String) : TaskRunner.Updates {
        override fun found(info: MediaInfo) =
            change(id) {
                if (it.state.isRunning) it.copy(state = TaskState.Downloading, info = info) else it
            }

        override fun progress(progress: Progress) = mutableProgress.update { it + (id to progress) }
    }

    @OptIn(FlowPreview::class)
    private suspend fun save() {
        var saved = storedTasks
        tasks.debounce(SAVE_DELAY).collect { tasks ->
            // Finished downloads are in the history.
            val unfinished = tasks.filterNot { it.state is TaskState.Completed }
            if (unfinished != saved && runCatching { store.save(unfinished) }.isSuccess) {
                saved = unfinished
            }
        }
    }

    private fun Task.afterRestart(): Task =
        if (state.isRunning || state == TaskState.Queued) {
            copy(state = TaskState.Canceled(isInterrupted = true))
        } else {
            this
        }

    companion object {
        const val MAX_RUNNING = 3
        private val SAVE_DELAY = 500.milliseconds
        private val INTERRUPTION = 3.seconds
    }
}
