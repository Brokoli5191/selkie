package app.brokoli5191.selkie.service

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.Notification
import android.content.Context
import android.os.Looper
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.FakeToolRepair
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Space
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskRunner
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.TaskStore
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.storage.FreeSpace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder

/** A real queue with downloads that end when the test says so. */
@OptIn(ExperimentalCoroutinesApi::class)
class TestQueue(
    stored: List<Task> = emptyList(),
    /** How much room there is on the phone. */
    var freeSpace: FreeSpace = FreeSpace.Unknown,
) {
    val scheduler = TestCoroutineScheduler()
    val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler))
    val network = MutableStateFlow(NetworkState(isConnected = true))
    val isHeld = MutableStateFlow(false)
    val repair = FakeToolRepair()
    private val runs = mutableMapOf<String, Run>()

    val downloader =
        Downloader(
            scope = scope,
            runner = Runner(),
            store = Store(stored),
            networks = network,
            mobileDataAllowed = MutableStateFlow(false),
            isHeld = isHeld,
            repairOf = { repair },
            spaceMeter = { _, _ -> Space(freeSpace) },
            dispatcher = StandardTestDispatcher(scheduler),
        )

    init {
        // What is done is never stored, so it comes from this start of the app.
        downloader.enqueue(stored.filter { it.state is TaskState.Completed })
    }

    fun add(task: Task): Task {
        downloader.enqueue(task)
        settle()
        return task
    }

    fun isRunning(task: Task) = runs[task.id]?.result?.isActive == true

    fun report(task: Task, progress: Progress) {
        runs.getValue(task.id).updates.progress(progress)
        settle()
    }

    fun complete(task: Task, vararg files: String) =
        end(task, TaskRunner.Result.Completed(files.asList()))

    fun fail(task: Task, error: TaskError = ERROR) = end(task, TaskRunner.Result.Failed(error))

    private fun end(task: Task, result: TaskRunner.Result) {
        runs.getValue(task.id).result.complete(result)
        settle()
    }

    /** Lets everybody react, the queue and the main thread, without any time going by. */
    fun settle() =
        repeat(5) {
            scheduler.runCurrent()
            shadowOf(Looper.getMainLooper()).idle()
        }

    fun close() = scope.cancel()

    private class Run(val updates: TaskRunner.Updates) {
        val result = CompletableDeferred<TaskRunner.Result>()
    }

    private inner class Runner : TaskRunner {
        override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
            val run = Run(updates)
            runs[task.id] = run
            return try {
                run.result.await()
            } finally {
                run.result.cancel()
            }
        }

        override suspend fun cleanUp(task: Task) = Unit
    }

    private class Store(private val stored: List<Task>) : TaskStore {
        override fun load() = stored

        override fun save(tasks: List<Task>) = Unit
    }

    companion object {
        val ERROR = TaskError(message = "gone", step = TaskError.Step.Download)
        val NO_SPACE =
            TaskError.of(ErrorCategory.StorageFull, "No space left", TaskError.Step.Download)
    }
}

fun video(title: String = "", state: TaskState = TaskState.Queued) =
    Task(
        url = "https://example.com/watch",
        job = Task.Job.Media(DownloadPreferences(title = title)),
        state = state,
    )

val Notification.title: String
    get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

val Notification.text: String
    get() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

/** What it says as soon as somebody opens it up. */
val Notification.bigText: String
    get() = extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()

val Notification.percent: Int
    get() = extras.getInt(Notification.EXTRA_PROGRESS)

/**
 * From now on, Android says that this is how a process of the app has ended the last time.
 *
 * @param reason one of those in [ApplicationExitInfo]
 */
fun Context.addExit(reason: Int, process: String = packageName) =
    shadowOf(getSystemService<ActivityManager>())
        .addApplicationExitInfo(
            ApplicationExitInfoBuilder.newBuilder()
                .setProcessName(process)
                .setReason(reason)
                .build(),
        )

/** Presses the last button, which can be the only one. */
fun Notification.press(context: Context) = actions.last().actionIntent.send(context, 0, null)
