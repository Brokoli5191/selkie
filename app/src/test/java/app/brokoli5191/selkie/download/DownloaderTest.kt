package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whose turn it is, and what the user can do with a task. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderTest {
    private val streams = MediaInfo(title = "Song", streams = listOf(MediaStream("140")))

    @Test
    fun `runs at most three tasks and begins with the oldest`() = runTest {
        val queue = TestQueue(this)

        queue.enqueue(5, 3, 1, 4, 2)
        assertEquals(listOf("1", "2", "3"), queue.runner.activeIds)

        queue.finish(2)
        assertEquals(listOf("1", "3", "4"), queue.runner.activeIds)
    }

    @Test
    fun `works through 200 tasks one after the other`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(*IntArray(200) { it })

        while (queue.runner.active.isNotEmpty()) {
            assertTrue(queue.runner.active.size <= 3)
            queue.finish(queue.runner.activeIds.first().toInt())
        }

        assertEquals(List(200) { "$it" }, queue.runner.runs.map { it.task.id })
        assertTrue(queue.downloader.tasks.value.all { it.state is TaskState.Completed })
    }

    @Test
    fun `tasks of the same moment keep the order of the list`() = runTest {
        val queue = TestQueue(this)
        val playlist = listOf("c", "a", "d", "b").map { task(1).copy(id = it) }

        queue.downloader.enqueue(playlist)
        runCurrent()

        assertEquals(listOf("c", "a", "d"), queue.runner.activeIds)
    }

    @Test
    fun `a restarted task goes to the end`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4, 5)
        queue.finish(1, failure(ErrorCategory.Unavailable))

        queue.downloader.restart("1")
        runCurrent()
        queue.finish(2)
        assertEquals(listOf("3", "4", "5"), queue.runner.activeIds)

        queue.finish(3)
        assertEquals(listOf("4", "5", "1"), queue.runner.activeIds)
    }

    @Test
    fun `a task goes from the lookup to the download to its files`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))

        queue.runner.latest(1).updates.found(streams)
        assertEquals(TaskState.Downloading, queue.stateOf(1))
        assertEquals(streams, queue.downloader.tasks.value.single().info)

        queue.finish(1, TaskRunner.Result.Completed(listOf("/video.mp4"), missing = 1, size = 84))
        val done = TaskState.Completed(listOf("/video.mp4"), missing = 1, size = 84)
        assertEquals(done, queue.stateOf(1))
    }

    @Test
    fun `a task keeps the pictures that were found next to its video`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        val picture = PostPart(MediaType.Image, "https://x.com/a/status/1", 2, 1, siblings = 1)

        queue.runner.latest(1).updates.found(streams, listOf(picture))

        val job = queue.downloader.tasks.value.single().job as Task.Job.Media
        assertEquals(listOf(picture), job.images)
    }

    @Test
    fun `there is no lookup if the streams are known and none for a command`() = runTest {
        val queue = TestQueue(this)
        val command = Task.Job.Command(CommandTemplate(1, "Audio", "-x"))

        queue.downloader.enqueue(task(1).copy(info = streams), task(2).copy(job = command))
        runCurrent()

        assertEquals(TaskState.Downloading, queue.stateOf(1))
        assertEquals(TaskState.Downloading, queue.stateOf(2))
    }

    @Test
    fun `nothing starts while yt-dlp is updated but running tasks go on`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        queue.isHeld.value = true
        queue.enqueue(2)
        assertEquals(listOf("1"), queue.runner.activeIds)
        queue.finish(1)
        assertTrue(queue.stateOf(1) is TaskState.Completed)
        assertEquals(TaskState.Queued, queue.stateOf(2))

        queue.isHeld.value = false
        runCurrent()
        assertEquals(listOf("2"), queue.runner.activeIds)
    }

    @Test
    fun `a task can be canceled while yt-dlp is updated`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.isHeld.value = true
        runCurrent()

        queue.downloader.cancel("1")
        runCurrent()

        assertTrue(queue.runner.active.isEmpty())
        assertTrue(queue.stateOf(1) is TaskState.Canceled)
    }

    @Test
    fun `a task that is canceled right after it was added never runs`() = runTest {
        val queue = TestQueue(this)

        queue.downloader.enqueue(task(1))
        queue.downloader.cancel("1")
        runCurrent()

        assertTrue(queue.runner.runs.isEmpty())
        assertEquals(TaskState.Canceled(), queue.stateOf(1))
    }

    @Test
    fun `a canceled task remembers how far it was`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.runner.latest(1).updates.progress(Progress(fraction = 0.4f))

        queue.downloader.cancel("1")
        runCurrent()

        assertEquals(TaskState.Canceled(0.4f), queue.stateOf(1))
        assertTrue(queue.downloader.progress.value.isEmpty())
    }

    @Test
    fun `the speed does not stay if nothing arrives any more`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        val updates = queue.runner.latest(1).updates
        val running = Progress(fraction = 0.4f, bytesPerSecond = 4_000_000, secondsLeft = 20)

        repeat(3) {
            updates.progress(running)
            advanceTimeBy(4.seconds)
            assertEquals(running, queue.downloader.progress.value["1"])
        }

        advanceTimeBy(2.seconds)
        assertEquals(
            Progress(fraction = 0.4f, bytesPerSecond = 0),
            queue.downloader.progress.value["1"],
        )
    }

    @Test
    fun `a canceled task keeps its place until its programs have ended`() = runTest {
        val queue = TestQueue(this)
        queue.runner.timeToStop = 2.seconds
        queue.enqueue(1, 2, 3, 4)

        queue.downloader.cancel("2")
        advanceTimeBy(1.seconds)
        assertEquals(TaskState.Queued, queue.stateOf(4))

        advanceTimeBy(2.seconds)
        assertEquals(listOf("1", "3", "4"), queue.runner.activeIds)
    }

    @Test
    fun `a restart waits until the canceled attempt has ended`() = runTest {
        val queue = TestQueue(this)
        queue.runner.timeToStop = 2.seconds
        queue.enqueue(1)
        queue.downloader.cancel("1")
        runCurrent()

        queue.downloader.restart("1")
        advanceTimeBy(1.seconds)
        assertEquals(listOf("run 1"), queue.runner.events)
        assertEquals(TaskState.Queued, queue.stateOf(1))

        advanceTimeBy(2.seconds)
        assertEquals(listOf("run 1", "stop 1", "run 1"), queue.runner.events)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `cancel and restart in the same moment begin a new attempt`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        queue.downloader.cancel("1")
        queue.downloader.restart("1")
        runCurrent()

        assertEquals(listOf("run 1", "stop 1", "run 1"), queue.runner.events)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `whatever a canceled attempt still says does not count`() = runTest {
        val queue = TestQueue(this)
        queue.runner.timeToStop = 2.seconds
        queue.enqueue(1)
        val old = queue.runner.latest(1)
        queue.downloader.cancel("1")
        queue.downloader.restart("1")
        runCurrent()

        old.updates.found(streams)
        old.updates.progress(Progress(fraction = 0.9f))
        old.result.complete(failure(ErrorCategory.Unknown))
        runCurrent()
        assertEquals(TaskState.Queued, queue.stateOf(1))

        advanceTimeBy(3.seconds)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
        assertTrue(queue.downloader.progress.value.isEmpty())
    }

    @Test
    fun `restarting does nothing to a task that runs or is complete`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2)
        queue.finish(2)

        queue.downloader.restart("1")
        queue.downloader.restart("2")
        runCurrent()

        assertEquals(listOf("run 1", "run 2", "stop 2"), queue.runner.events)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `several tasks start again in the order of the list`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4, 5, 6)
        queue.finish(1)
        queue.downloader.cancelAll()
        runCurrent()

        queue.downloader.restartAll(listOf(6, 4, 1, 2, 5).map { queue.taskOf(it)!! })
        runCurrent()

        assertEquals(listOf("2", "4", "5"), queue.runner.activeIds)
        assertEquals(TaskState.Queued, queue.stateOf(6))
        assertEquals(TaskState.Canceled(), queue.stateOf(3))
        assertTrue(queue.stateOf(1) is TaskState.Completed)
    }

    @Test
    fun `what was interrupted can start again without the rest`() = runTest {
        val interrupted = TaskState.Canceled(isInterrupted = true)
        val stored =
            listOf(task(1, interrupted), task(2, TaskState.Canceled()), task(3, interrupted))
        val queue = TestQueue(this, FakeTaskStore(stored))
        runCurrent()

        queue.downloader.restartInterrupted()
        runCurrent()

        assertEquals(listOf("1", "3"), queue.runner.activeIds)
    }

    @Test
    fun `canceling does not hide why a task has failed`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.finish(1, failure(ErrorCategory.Drm))

        queue.downloader.cancel("1")

        assertTrue(queue.stateOf(1) is TaskState.Failed)
    }

    @Test
    fun `removing during the lookup deletes the files after the programs have ended`() = runTest {
        val queue = TestQueue(this)
        queue.runner.timeToStop = 2.seconds
        queue.enqueue(1)

        queue.downloader.remove("1")
        advanceTimeBy(1.seconds)
        assertNull(queue.stateOf(1))
        assertEquals(listOf("run 1"), queue.runner.events)

        // An answer that comes too late must not bring the task back.
        queue.runner.latest(1).updates.found(streams)
        advanceTimeBy(2.seconds)
        assertEquals(listOf("run 1", "stop 1", "clean up 1"), queue.runner.events)
        assertTrue(queue.downloader.tasks.value.isEmpty())
        assertTrue(queue.downloader.progress.value.isEmpty())
    }

    @Test
    fun `removing a canceled task waits for its programs as well`() = runTest {
        val queue = TestQueue(this)
        queue.runner.timeToStop = 2.seconds
        queue.enqueue(1)
        queue.downloader.cancel("1")
        advanceTimeBy(1.seconds)

        queue.downloader.remove("1")
        advanceTimeBy(5.seconds)

        assertEquals(listOf("run 1", "stop 1", "clean up 1"), queue.runner.events)
    }

    @Test
    fun `a task that is removed right after it was added never runs`() = runTest {
        val queue = TestQueue(this)

        queue.downloader.enqueue(task(1))
        queue.downloader.remove("1")
        runCurrent()

        assertEquals(listOf("clean up 1"), queue.runner.events)
    }

    @Test
    fun `stopped tasks can be removed in every state`() = runTest {
        val states =
            listOf(
                TaskState.Canceled(),
                failure(ErrorCategory.Drm).let { TaskState.Failed(it.error) },
                TaskState.Completed(emptyList()),
                TaskState.WaitingForNetwork(TaskState.Reason.Offline),
            )
        val tasks = states.mapIndexed { i, state -> task(i, state) }
        // What is done is never stored, so it comes from this start of the app.
        val (done, stored) = tasks.partition { it.state is TaskState.Completed }
        val queue = TestQueue(this, FakeTaskStore(stored), network = OFFLINE)
        queue.downloader.enqueue(done)

        tasks.forEach { queue.downloader.remove(it.id) }
        runCurrent()

        assertEquals(List(4) { "clean up $it" }, queue.runner.events)
        assertTrue(queue.downloader.tasks.value.isEmpty())
    }

    @Test
    fun `removing makes room for the next task`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)

        queue.downloader.remove("1")
        runCurrent()

        assertEquals(listOf("2", "3", "4"), queue.runner.activeIds)
    }

    @Test
    fun `an exception during the lookup is a failed lookup`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        queue.runner.latest(1).result.completeExceptionally(IOException("Broken pipe"))
        runCurrent()

        val error = (queue.stateOf(1) as TaskState.Failed).error
        assertEquals(ErrorCategory.Unknown, error.category)
        assertEquals(TaskError.Step.LookUp, error.step)
        assertTrue("Broken pipe" in error.message)
    }

    @Test
    fun `a full phone is recognized wherever it gets in the way`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        val full = IOException("write failed: ENOSPC (No space left on device)")
        queue.runner.latest(1).result.completeExceptionally(IOException("Not unpacked", full))
        runCurrent()

        val error = (queue.stateOf(1) as TaskState.Failed).error
        assertEquals(ErrorCategory.StorageFull, error.category)
        assertEquals(
            "java.io.IOException: Not unpacked\nCaused by: " +
                "java.io.IOException: write failed: ENOSPC (No space left on device)",
            error.message,
        )
    }

    @Test
    fun `an exception after the lookup is a failed download`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4)
        queue.runner.latest(1).updates.found(streams)

        queue.runner.latest(1).result.completeExceptionally(IOException("Broken pipe"))
        runCurrent()

        assertEquals(
            TaskError.Step.Download,
            (queue.stateOf(1) as TaskState.Failed).error.step,
        )
        assertEquals(listOf("2", "3", "4"), queue.runner.activeIds)
    }

    @Test
    fun `a timeout inside the runner is a failure and no endless download`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        val timeout =
            try {
                withTimeout(1.seconds) { awaitCancellation() }
            } catch (e: TimeoutCancellationException) {
                e
            }

        // It is a CancellationException, but nobody has canceled the task.
        queue.runner.latest(1).result.completeExceptionally(timeout)
        runCurrent()

        assertTrue(queue.runner.active.isEmpty())
        assertFalse("still ${queue.stateOf(1)}", queue.stateOf(1)!!.isRunning)
    }

    @Test
    fun `everything that is active can be canceled at once`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2, 3, 4, 5)
        queue.finish(1)
        queue.finish(2, failure(ErrorCategory.Drm))

        queue.downloader.cancelAll()
        runCurrent()

        assertEquals(TaskState.Completed(listOf("/video.mp4")), queue.stateOf(1))
        assertTrue(queue.stateOf(2) is TaskState.Failed)
        assertEquals(List(3) { TaskState.Canceled() }, listOf(3, 4, 5).map(queue::stateOf))
        assertTrue(queue.runner.active.isEmpty())
    }
}
