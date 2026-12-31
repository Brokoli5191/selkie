package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What is left of the queue when the app starts again. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderStorageTest {
    @get:Rule val folder = TemporaryFolder()

    // The app creates the queue on the main thread, before there is any window.
    @Test
    fun `nobody has to wait until the file has been read`() = runTest {
        val store = FakeTaskStore(listOf(task(1, TaskState.Canceled())))

        val queue = TestQueue(this, store, isRead = false)
        assertEquals(0, store.reads)
        queue.downloader.awaitTasks()

        assertEquals(1, store.reads)
        assertEquals(TaskState.Canceled(), queue.stateOf(1))
    }

    @Test
    fun `knows what was still going on when the app ended`() = runTest {
        val offline = TaskState.WaitingForNetwork(TaskState.Reason.Offline)
        val canceled = TaskState.Canceled(isInterrupted = true)
        val store =
            FakeTaskStore(
                listOf(task(1, TaskState.Downloading), task(2, canceled), task(3, offline)),
            )

        val queue = TestQueue(this, store)

        assertEquals(setOf("1", "3"), queue.downloader.awaitTasks())
        assertEquals(listOf(true, true, false), (1..3).map { queue.stateOf(it)!!.wasInterrupted })
    }

    @Test
    fun `what somebody wants before that happens right after it`() = runTest {
        val failed = TaskState.Failed(failure(ErrorCategory.Drm).error)
        val waiting = TaskState.WaitingForNetwork(TaskState.Reason.Offline)
        val store = FakeTaskStore(listOf(task(1, failed), task(2, waiting), task(3, failed)))
        val queue = TestQueue(this, store, isRead = false)

        queue.downloader.restart("1")
        queue.downloader.cancel("2")
        queue.downloader.remove("3")
        queue.downloader.enqueue(task(4), task(5))
        queue.downloader.cancel("5")
        runCurrent()

        val states = listOf(TaskState.LookingUp, TaskState.Canceled(), TaskState.LookingUp)
        assertEquals(states + TaskState.Canceled(), listOf(1, 2, 4, 5).map(queue::stateOf))
        advanceTimeBy(1.seconds)
        assertEquals(listOf("1", "2", "4", "5"), store.writes.single().map { it.id })
    }

    @Test
    fun `the cause of an error survives a restart of the app`() = runTest {
        val file = folder.root.resolve("tasks.json")
        val queue = TestQueue(this, FileTaskStore(file))
        val message = "WARNING: nothing important\n".repeat(200) + "ERROR: Sign in to go on"
        val error = TaskError.of(ErrorCategory.LoginRequired, message, TaskError.Step.LookUp)
        queue.enqueue(1)
        queue.finish(1, TaskRunner.Result.Failed(error))
        advanceTimeBy(1.seconds)

        val afterwards = TestQueue(this, FileTaskStore(file))

        val stored = (afterwards.stateOf(1) as TaskState.Failed).error
        assertEquals(ErrorCategory.LoginRequired, stored.category)
        assertEquals(TaskError.Step.LookUp, stored.step)
        assertTrue(stored.message.endsWith("ERROR: Sign in to go on"))
        assertTrue(stored.message.length <= 1000)
    }

    @Test
    fun `progress is never written`() = runTest {
        val store = FakeTaskStore()
        val queue = TestQueue(this, store)
        queue.enqueue(1)
        advanceTimeBy(1.seconds)
        assertEquals(1, store.writes.size)

        repeat(1000) {
            queue.runner.latest(1).updates.progress(Progress(fraction = it / 1000f))
            advanceTimeBy(100.milliseconds)
        }

        assertEquals(1, store.writes.size)
    }

    @Test
    fun `many changes in a short time are written once`() = runTest {
        val store = FakeTaskStore()
        val queue = TestQueue(this, store)

        repeat(20) {
            queue.enqueue(it)
            advanceTimeBy(100.milliseconds)
        }
        advanceTimeBy(1.seconds)

        assertEquals(20, store.writes.single().size)
    }

    @Test
    fun `nothing is written if nothing has changed`() = runTest {
        val store = FakeTaskStore(listOf(task(1, TaskState.Canceled())))

        TestQueue(this, store)
        advanceTimeBy(10.seconds)

        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun `complete and removed tasks are not kept`() = runTest {
        val store = FakeTaskStore()
        val queue = TestQueue(this, store)
        queue.enqueue(1, 2, 3)
        advanceTimeBy(1.seconds)

        queue.finish(1)
        queue.downloader.remove("2")
        advanceTimeBy(1.seconds)

        assertEquals(listOf("3"), store.writes.last().map { it.id })
    }

    // Android can end the app as soon as nothing is running, and then somebody would be asked to go
    // on with what is there already.
    @Test
    fun `a task that is done is taken out at once`() = runTest {
        val store = FakeTaskStore()
        val queue = TestQueue(this, store)
        queue.enqueue(1, 2)
        advanceTimeBy(1.seconds)

        queue.finish(1)
        assertEquals(listOf("2"), store.writes.last().map { it.id })
        queue.finish(2)
        assertEquals(emptyList<Task>(), store.writes.last())
        assertEquals(3, store.writes.size)
    }

    @Test
    fun `a private task is forgotten once it has ended, whatever the end was`() = runTest {
        val store = FakeTaskStore()
        val queue = TestQueue(this, store)
        queue.downloader.enqueue((1..4).map { privateTask(it) })
        advanceTimeBy(1.seconds)
        assertEquals(4, store.writes.last().size)

        queue.finish(1)
        queue.finish(2, failure(ErrorCategory.Drm))
        queue.downloader.cancel("3")
        advanceTimeBy(1.seconds)

        assertEquals(listOf("4"), store.writes.last().map { it.id })
        // As long as Selkie is there, somebody can still try again.
        assertEquals((1..4).map { "$it" }, queue.downloader.tasks.value.map { it.id })
    }

    @Test
    fun `of the private tasks, only those are still there that nobody has ended`() = runTest {
        val states =
            listOf(
                TaskState.Failed(failure(ErrorCategory.Drm).error),
                TaskState.Canceled(),
                TaskState.Canceled(isInterrupted = true),
                TaskState.Downloading,
                TaskState.WaitingForNetwork(TaskState.Reason.Offline),
            )
        // Nobody gets a live stream a second time.
        val unsaved = privateTask(5, states.first()).copy(recording = Task.Recording.Stopped)
        val tasks = states.mapIndexed { i, state -> privateTask(i, state) } + unsaved
        val store = FakeTaskStore(tasks)

        val queue = TestQueue(this, store)
        advanceTimeBy(1.seconds)

        assertEquals(listOf("2", "3", "4", "5"), queue.downloader.tasks.value.map { it.id })
        assertEquals(listOf("2", "3", "4", "5"), store.writes.last().map { it.id })
    }

    private fun privateTask(number: Int, state: TaskState = TaskState.Queued) =
        task(number, state).copy(job = Task.Job.Media(DownloadPreferences(incognito = true)))

    @Test
    fun `tasks that ran when the app was closed do not start by themselves`() = runTest {
        val states = listOf(TaskState.Queued, TaskState.LookingUp, TaskState.Downloading)
        val store = FakeTaskStore(states.mapIndexed { i, state -> task(i, state) })

        val queue = TestQueue(this, store)
        advanceTimeBy(10.seconds)

        assertTrue(queue.runner.runs.isEmpty())
        val interrupted = TaskState.Canceled(isInterrupted = true)
        assertEquals(List(3) { interrupted }, queue.downloader.tasks.value.map { it.state })
    }

    @Test
    fun `an interrupted task can go on`() = runTest {
        val queue = TestQueue(this, FakeTaskStore(listOf(task(1, TaskState.Downloading))))

        queue.downloader.restart("1")
        runCurrent()

        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `a full phone does not stop the queue and is written to as soon as possible`() = runTest {
        val store = FakeTaskStore()
        val queue = TestQueue(this, store)
        store.isFull = true
        queue.enqueue(1, 2)
        advanceTimeBy(1.seconds)
        assertEquals(listOf("1", "2"), queue.runner.activeIds)

        store.isFull = false
        queue.finish(1, failure(ErrorCategory.Drm))
        advanceTimeBy(1.seconds)

        assertEquals(listOf("1", "2"), store.writes.single().map { it.id })
    }

    @Test
    fun `changes without end are written nevertheless`() = runTest {
        val store = FakeTaskStore()
        val queue = TestQueue(this, store)

        repeat(100) {
            queue.enqueue(it)
            advanceTimeBy(200.milliseconds)
        }

        // 20 seconds in which there was never a pause.
        assertTrue("${store.writes.size} writes", store.writes.size in 3..5)
    }
}
