package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the queue does with live streams. What becomes of their files is up to [LiveRunner]. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderRecordingTest {
    private val stream =
        MediaInfo(title = "Otters", streams = listOf(MediaStream("1")), isLive = true)
    private val waiting = TaskState.WaitingForNetwork(TaskState.Reason.Offline)

    /** @param isWatched whether the runner wants to know when somebody stops it */
    private fun TestScope.recording(isWatched: Boolean = true): TestQueue {
        val queue = TestQueue(this)
        queue.enqueue(1)
        val updates = queue.runner.latest(1).updates
        updates.found(stream)
        if (isWatched) backgroundScope.launch { updates.awaitStop() }
        runCurrent()
        return queue
    }

    private fun TestQueue.recording() = taskOf(1)!!.recording

    private fun TestScope.stop(queue: TestQueue) {
        queue.downloader.cancel("1")
        runCurrent()
    }

    @Test
    fun `only a live stream is a recording`() = runTest {
        val queue = recording()
        assertTrue(queue.taskOf(1)!!.isRecording)

        // It was over when the connection came back, and the website has a video of it.
        queue.runner.latest(1).updates.found(stream.copy(isLive = false))

        assertNull(queue.recording())
        assertFalse(queue.taskOf(1)!!.isRecording)
        assertFalse(queue.taskOf(1)!!.hasUnsavedRecording)

        // Nobody has said so, but there is no end to it.
        queue.runner.latest(1).updates.found(stream)

        assertTrue(queue.taskOf(1)!!.isRecording)
    }

    @Test
    fun `a recording can be lost until it is saved`() = runTest {
        val queue = recording()
        assertTrue(queue.taskOf(1)!!.hasUnsavedRecording)

        queue.finish(1, failure(ErrorCategory.StorageFull))
        assertTrue("What there is of it is still there", queue.taskOf(1)!!.hasUnsavedRecording)

        queue.downloader.restart("1")
        runCurrent()
        queue.finish(1)
        assertFalse(queue.taskOf(1)!!.hasUnsavedRecording)
    }

    @Test
    fun `whoever stops a recording does not stop the runner`() = runTest {
        val queue = recording()
        val run = queue.runner.latest(1)
        val stop = async { run.updates.awaitStop() }
        runCurrent()
        assertFalse(stop.isCompleted)

        stop(queue)

        assertTrue(stop.isCompleted)
        assertEquals(listOf(run), queue.runner.active)
        assertEquals(TaskState.Downloading, queue.stateOf(1))
        queue.finish(1)
        assertEquals(TaskState.Completed(listOf("/video.mp4")), queue.stateOf(1))
    }

    @Test
    fun `there is nothing more to stop while a recording is being saved`() = runTest {
        val queue = recording()
        stop(queue)

        stop(queue)
        queue.downloader.cancelAll()
        runCurrent()

        assertEquals(TaskState.Downloading, queue.stateOf(1))
        assertEquals(1, queue.runner.active.size)
        // The runner may look at the stream once more before it notices.
        queue.runner.latest(1).updates.found(stream)
        assertEquals(Task.Recording.Stopped, queue.recording())
    }

    @Test
    fun `everybody else is canceled when all are`() = runTest {
        val queue = recording()
        queue.enqueue(2)

        queue.downloader.cancelAll()
        runCurrent()

        assertEquals(TaskState.Canceled(), queue.stateOf(2))
        assertEquals(listOf("1"), queue.runner.activeIds)
        assertEquals(Task.Recording.Stopped, queue.recording())
    }

    @Test
    fun `a recording that waits for the network can be saved without it`() = runTest {
        val queue = recording()
        queue.change(OFFLINE)
        advanceTimeBy(4.seconds)
        assertEquals(waiting, queue.stateOf(1))
        assertTrue(queue.runner.active.isEmpty())

        stop(queue)

        assertEquals(Task.Recording.Stopped, queue.runner.latest(1).task.recording)
        queue.finish(1)
        assertTrue(queue.stateOf(1) is TaskState.Completed)
    }

    @Test
    fun `it goes on by itself when the network is back`() = runTest {
        val queue = recording()
        queue.change(OFFLINE)
        advanceTimeBy(4.seconds)

        queue.change(WIFI)

        val task = queue.runner.latest(1).task
        assertEquals(2, queue.runner.runs.size)
        assertEquals(Task.Recording.Running, task.recording)
        assertEquals("It knows what to save if the stream is over", stream, task.info)
    }

    @Test
    fun `whoever stops before there is anything can begin anew`() = runTest {
        val queue = recording()
        stop(queue)

        queue.finish(1, TaskRunner.Result.Nothing)
        assertEquals(TaskState.Canceled(), queue.stateOf(1))

        queue.downloader.restart("1")
        runCurrent()
        assertNull(queue.runner.latest(1).task.recording)
    }

    // For example if the folder is gone. The next attempt must not record any more.
    @Test
    fun `what could not be saved can be saved later`() = runTest {
        val queue = recording()
        stop(queue)

        queue.finish(1, failure(ErrorCategory.FolderProblem))
        assertTrue(queue.stateOf(1) is TaskState.Failed)
        assertEquals(1, queue.runner.runs.size)

        queue.downloader.restart("1")
        runCurrent()
        assertEquals(Task.Recording.Stopped, queue.runner.latest(1).task.recording)
    }

    @Test
    fun `stopping it in the last moment saves it as well`() = runTest {
        val queue = recording(isWatched = false)
        // The queue waits a moment, because the phone can notice later that it is offline.
        queue.finish(1, failure(ErrorCategory.Network))
        assertEquals(TaskState.Downloading, queue.stateOf(1))

        stop(queue)
        advanceTimeBy(2.seconds)

        assertEquals(2, queue.runner.runs.size)
        assertEquals(Task.Recording.Stopped, queue.runner.latest(1).task.recording)
        // If that fails, it does not begin once more.
        queue.finish(1, failure(ErrorCategory.Unknown))
        assertTrue(queue.stateOf(1) is TaskState.Failed)
    }

    @Test
    fun `a recording is still one after the app was closed`() = runTest {
        val states = mapOf("1" to Task.Recording.Running, "2" to Task.Recording.Stopped)
        val tasks = states.map { (id, recording) ->
            task(id.toInt(), TaskState.Downloading).copy(info = stream, recording = recording)
        }
        val queue = TestQueue(this, store = FakeTaskStore(tasks))
        assertEquals(TaskState.Canceled(isInterrupted = true), queue.stateOf(1))

        states.keys.forEach(queue.downloader::restart)
        runCurrent()

        assertEquals(states, queue.runner.active.associate { it.task.id to it.task.recording })
    }
}
