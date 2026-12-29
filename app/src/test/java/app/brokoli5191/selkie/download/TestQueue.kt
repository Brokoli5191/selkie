package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.storage.FreeSpace
import java.io.IOException
import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext

val WIFI = NetworkState(isConnected = true, isMetered = false, id = 1)
val MOBILE_DATA = NetworkState(isConnected = true, isMetered = true, id = 2)
/** The Wi-Fi of another phone, which counts as mobile data. */
val HOTSPOT = NetworkState(isConnected = true, isMetered = true, id = 3, isWifi = true)
/** The Wi-Fi of a hotel in which nobody has signed in yet. */
val LOGIN_PAGE = NetworkState(isConnected = false, id = 4, isWifi = true, wantsLogin = true)
val OFFLINE = NetworkState.Offline

val DONE = TaskRunner.Result.Completed(listOf("/video.mp4"))

fun failure(category: ErrorCategory, tool: Tool = Tool.YtDlp) =
    TaskRunner.Result.Failed(
        TaskError.of(category, "It did not work", TaskError.Step.Download, tool),
    )

/** The website gets too many requests and has said so. */
val REFUSAL =
    TaskRunner.Result.Failed(
        TaskError.of(
            ErrorCategory.Network,
            "HTTP Error 429: Too Many Requests",
            TaskError.Step.Download,
            asksForBreak = true,
        ),
    )

/** A higher [number] is a younger task. */
fun task(number: Int, state: TaskState = TaskState.Queued) =
    Task(
        url = "https://example.org/$number",
        job = Task.Job.Media(DownloadPreferences()),
        state = state,
        id = "$number",
        createdAt = number.toLong(),
    )

/** Every run goes on until the test completes its [Run.result]. */
class FakeTaskRunner : TaskRunner {
    class Run(val task: Task, val updates: TaskRunner.Updates, val timeToStop: Duration) {
        val result = CompletableDeferred<TaskRunner.Result>()
    }

    /** All runs that ever began. */
    val runs = mutableListOf<Run>()

    /** Those that have not ended yet, also if they are canceled. */
    val active = mutableListOf<Run>()

    /** What happened, for example `run 1`, `stop 1`, `clean up 1`. */
    val events = mutableListOf<String>()

    /** How long the programs of the next runs take to end. */
    var timeToStop = Duration.ZERO

    val activeIds: List<String>
        get() = active.map { it.task.id }

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        val run = Run(task, updates, timeToStop)
        runs += run
        active += run
        events += "run ${task.id}"
        try {
            return run.result.await()
        } finally {
            withContext(NonCancellable) { delay(run.timeToStop) }
            active -= run
            events += "stop ${task.id}"
        }
    }

    override suspend fun cleanUp(task: Task) {
        events += "clean up ${task.id}"
    }

    fun latest(id: Int) = runs.last { it.task.id == "$id" }
}

class FakeTaskStore(private val stored: List<Task> = emptyList()) : TaskStore {
    var reads = 0
        private set

    val writes = mutableListOf<List<Task>>()
    var isFull = false

    override fun load() = stored.also { reads++ }

    override fun save(tasks: List<Task>) {
        if (isFull) throw IOException("No space left on device")
        writes += tasks
    }
}

/** A phone with as much room as a test wants, by default without any end. */
class FakeSpaceMeter : SpaceMeter {
    var free = FreeSpace.Unknown
    val kept = mutableMapOf<String, Kept>()

    /** What other apps have in their caches, and Android deletes if somebody asks for room. */
    var caches = 0L

    var timeToMeasure = Duration.ZERO

    /** Whose files it has measured, in the order of the questions. */
    val questions = mutableListOf<List<String>>()

    override suspend fun measure(tasks: List<Task>, wanted: Long): Space {
        questions += tasks.map(Task::id)
        delay(timeToMeasure)
        val missing = wanted - free.phone
        if (missing in 1..caches) {
            caches -= missing
            free = free.copy(phone = wanted)
        }
        return Space(free, kept.toMap())
    }
}

/**
 * A queue in virtual time together with everything around it.
 *
 * @param isRead whether the queue knows already what is in the [store]
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TestQueue(
    private val test: TestScope,
    store: TaskStore = FakeTaskStore(),
    network: NetworkState = WIFI,
    isRead: Boolean = true,
) {
    val runner = FakeTaskRunner()
    val repair = FakeToolRepair()
    val galleryDlRepair = FakeToolRepair(Tool.GalleryDl)
    val spaceMeter = FakeSpaceMeter()
    val networks = MutableStateFlow(network)
    val mobileDataAllowed = MutableStateFlow(false)
    val isHeld = MutableStateFlow(false)
    val isSettingUp = MutableStateFlow(false)

    /** What the clock of the phone shows. Somebody can change it. */
    var now: Long
        get() = clock + test.currentTime
        set(value) {
            clock = value - test.currentTime
        }

    private var clock = 1_000_000L

    val downloader =
        Downloader(
            scope = test.backgroundScope,
            runner = runner,
            store = store,
            networks = networks,
            mobileDataAllowed = mobileDataAllowed,
            isHeld = isHeld,
            repairOf = ::repairOf,
            isSettingUp = isSettingUp,
            spaceMeter = spaceMeter,
            dispatcher = StandardTestDispatcher(test.testScheduler),
            now = ::now,
        )

    init {
        if (isRead) test.runCurrent()
    }

    fun repairOf(tool: Tool): ToolRepair =
        when (tool) {
            Tool.YtDlp -> repair
            Tool.GalleryDl -> galleryDlRepair
        }

    fun enqueue(vararg numbers: Int) {
        downloader.enqueue(numbers.map { task(it) })
        test.runCurrent()
    }

    fun change(network: NetworkState) {
        networks.value = network
        test.runCurrent()
    }

    fun finish(id: Int, result: TaskRunner.Result = DONE) {
        runner.latest(id).result.complete(result)
        test.runCurrent()
    }

    fun stateOf(id: Int): TaskState? = taskOf(id)?.state

    fun taskOf(id: Int): Task? = downloader.tasks.value.find { it.id == "$id" }
}
