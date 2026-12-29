package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.download.TaskState.Queued
import app.brokoli5191.selkie.download.TaskState.WaitingForSpace
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.storage.FreeSpace
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The queue on a phone that is nearly full. The numbers themselves are up to [sharing]. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderSpaceTest {
    private val full = failure(ErrorCategory.StorageFull)

    /** It needs twice its [size] until it is done. */
    private fun film(number: Int, size: Long? = 1_000 * MB, state: TaskState = Queued): Task {
        val stream = MediaStream("18", "mp4", "avc1.42001E", "mp4a.40.2", size = size)
        return task(number, state).copy(info = MediaInfo(streams = listOf(stream)))
    }

    private fun song(number: Int) = film(number, size = 5 * MB)

    private fun TestScope.queueOf(vararg tasks: Task, free: Long): TestQueue {
        val queue = TestQueue(this)
        queue.spaceMeter.free = FreeSpace(free)
        queue.downloader.enqueue(*tasks)
        runCurrent()
        return queue
    }

    private fun TestQueue.isWaiting(id: Int) = stateOf(id) is WaitingForSpace

    private fun TestScope.makeRoom(queue: TestQueue, phone: Long) {
        queue.spaceMeter.free = FreeSpace(phone)
        queue.downloader.lookForSpace()
        runCurrent()
    }

    @Test
    fun `those behind a film that does not fit do not run into the same wall`() = runTest {
        val queue = queueOf(film(1), film(2), film(3), film(4), film(5), free = 100 * MB)

        queue.finish(1, full)

        assertTrue(queue.isWaiting(1))
        assertTrue(queue.isWaiting(4))
        assertTrue(queue.isWaiting(5))
        assertEquals("Nobody stops what is running", listOf("2", "3"), queue.runner.activeIds)
        assertEquals(3, queue.runner.runs.size)
    }

    @Test
    fun `a song still fits when a film does not`() = runTest {
        val queue = queueOf(film(1), film(2), film(3), film(4), song(5), free = 100 * MB)
        queue.finish(2)
        queue.finish(3)
        assertEquals(listOf("1", "4", "5"), queue.runner.activeIds)

        queue.downloader.enqueue(film(6), song(7))
        queue.finish(1, full)

        assertTrue(queue.isWaiting(6))
        assertEquals(listOf("4", "5", "7"), queue.runner.activeIds)
    }

    @Test
    fun `nobody begins before the queue knows how much is free`() = runTest {
        val queue = queueOf(film(1), film(2), film(3), film(4), free = 100 * MB)
        queue.spaceMeter.timeToMeasure = 5.seconds

        queue.finish(1, full)
        advanceTimeBy(30.seconds)

        assertTrue(queue.isWaiting(4))
        assertEquals(3, queue.runner.runs.size)
    }

    @Test
    fun `they go on by themselves as soon as there is room`() = runTest {
        val queue = queueOf(film(1), free = 100 * MB)
        queue.finish(1, full)
        val missing = (queue.stateOf(1) as WaitingForSpace).missing
        assertEquals(1_950 * MB, missing)

        queue.spaceMeter.free = FreeSpace(1_900 * MB)
        advanceTimeBy(61.seconds)
        assertEquals(150 * MB, (queue.stateOf(1) as WaitingForSpace).missing)

        queue.spaceMeter.free = FreeSpace(2_050 * MB)
        advanceTimeBy(61.seconds)
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `they go on at once when somebody comes back and has made room`() = runTest {
        val queue = queueOf(film(1), free = 100 * MB)
        queue.finish(1, full)

        makeRoom(queue, 10_000 * MB)

        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `only as many go on as fit`() = runTest {
        val queue = queueOf(film(1), film(2), free = 0)
        queue.finish(1, full)
        queue.finish(2, full)

        makeRoom(queue, 2_100 * MB)
        assertEquals(listOf("1"), queue.runner.activeIds)
        assertTrue(queue.isWaiting(2))

        queue.spaceMeter.free = FreeSpace(1_100 * MB)
        queue.finish(1)
        assertTrue(queue.isWaiting(2))

        makeRoom(queue, 2_100 * MB)
        assertEquals(listOf("2"), queue.runner.activeIds)
    }

    @Test
    fun `Android makes room before anybody has to wait`() = runTest {
        val queue = queueOf(film(1), film(2), free = 500 * MB)
        queue.spaceMeter.caches = 5_000 * MB

        queue.finish(1, full)

        assertEquals(listOf("2", "1"), queue.runner.activeIds)
    }

    @Test
    fun `whoever fails although there is room has another problem`() = runTest {
        val queue = queueOf(film(1), free = 1_900 * MB)

        queue.finish(1, full)
        assertTrue(queue.isWaiting(1))
        makeRoom(queue, 2_100 * MB)
        queue.finish(1, full)

        assertEquals(TaskState.Failed(full.error), queue.stateOf(1))
        assertEquals(2, queue.runner.runs.size)
    }

    @Test
    fun `nobody waits for a program that cannot be installed`() = runTest {
        val queue = queueOf(film(1), free = 0)
        val error = full.error.copy(step = TaskError.Step.Install)

        queue.finish(1, TaskRunner.Result.Failed(error))

        assertEquals(TaskState.Failed(error), queue.stateOf(1))
    }

    @Test
    fun `without a size it waits until there is as much as usual`() = runTest {
        val queue = queueOf(film(1, size = null), free = 100 * MB)

        queue.finish(1, full)
        assertEquals(null, (queue.stateOf(1) as WaitingForSpace).missing)
        makeRoom(queue, 900 * MB)
        assertTrue(queue.isWaiting(1))
        makeRoom(queue, 1_000 * MB)

        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `it only looks as long as somebody waits`() = runTest {
        val queue = queueOf(film(1), film(2), free = 100 * MB)
        queue.finish(1)
        advanceTimeBy(1.hours)
        assertEquals(emptyList<Any>(), queue.spaceMeter.questions)

        queue.finish(2, full)
        advanceTimeBy(1.hours)
        assertTrue(queue.spaceMeter.questions.size in 60..70)

        queue.downloader.cancel("2")
        runCurrent()
        queue.spaceMeter.questions.clear()
        advanceTimeBy(1.hours)
        assertEquals(emptyList<Any>(), queue.spaceMeter.questions)
    }

    // What somebody does in the meantime

    @Test
    fun `whoever wants to try it anyway can do that`() = runTest {
        val queue = queueOf(film(1), film(2), free = 100 * MB)
        queue.finish(1, full)
        queue.finish(2, full)

        queue.downloader.tryNow("2")
        runCurrent()
        assertEquals(listOf("2"), queue.runner.activeIds)
        assertTrue(queue.isWaiting(1))

        queue.finish(2, full)
        assertTrue("It has had its try", queue.isWaiting(2))
        advanceTimeBy(5.minutes)
        assertEquals(3, queue.runner.runs.size)
    }

    @Test
    fun `it can be canceled and started again`() = runTest {
        val queue = queueOf(film(1), film(2), free = 100 * MB)
        queue.finish(1, full)

        queue.downloader.cancel("1")
        runCurrent()
        assertEquals(TaskState.Canceled(), queue.stateOf(1))

        // Nobody waits any more, so nothing keeps it from trying.
        queue.downloader.restart("1")
        runCurrent()
        assertEquals(listOf("2", "1"), queue.runner.activeIds)
    }

    @Test
    fun `whatever gets removed makes room for the others`() = runTest {
        val queue = queueOf(film(1), film(2), free = 0)
        queue.spaceMeter.kept["1"] = Kept(unfinished = 900 * MB)
        queue.finish(1, full)
        queue.finish(2, full)

        queue.spaceMeter.free = FreeSpace(3_000 * MB)
        queue.downloader.remove("1")
        runCurrent()

        assertTrue("clean up 1" in queue.runner.events)
        assertEquals(listOf("2"), queue.runner.activeIds)
    }

    @Test
    fun `it waits for the network only when there is room`() = runTest {
        val queue = queueOf(film(1), free = 0)
        queue.finish(1, full)

        queue.change(OFFLINE)
        advanceTimeBy(4.seconds)
        assertTrue(queue.isWaiting(1))
        makeRoom(queue, 10_000 * MB)
        assertEquals(TaskState.WaitingForNetwork(TaskState.Reason.Offline), queue.stateOf(1))

        queue.change(WIFI)
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `nothing starts while the queue is held`() = runTest {
        val queue = queueOf(film(1), free = 0)
        queue.finish(1, full)
        queue.isHeld.value = true

        makeRoom(queue, 10_000 * MB)
        assertEquals(Queued, queue.stateOf(1))
        assertTrue(queue.runner.active.isEmpty())

        queue.isHeld.value = false
        runCurrent()
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    // After a restart

    @Test
    fun `it goes on by itself after a restart`() = runTest {
        val waiting = film(1, state = WaitingForSpace(2_000 * MB, missing = 500 * MB))
        val queue = TestQueue(this, FakeTaskStore(listOf(waiting, film(2))), isRead = false)
        queue.spaceMeter.free = FreeSpace(1_800 * MB)
        runCurrent()

        assertEquals(WaitingForSpace(2_000 * MB, missing = 200 * MB), queue.stateOf(1))
        // The other one has not been told to wait for anything.
        assertEquals(TaskState.Canceled(isInterrupted = true), queue.stateOf(2))

        makeRoom(queue, 2_000 * MB)
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    // With an SD card

    @Test
    fun `a full card only stops what goes there`() = runTest {
        val queue = queueOf(film(1), film(2), film(3), film(4), free = 50_000 * MB)
        queue.spaceMeter.free = FreeSpace(phone = 50_000 * MB, card = 100 * MB)
        queue.spaceMeter.kept["1"] = Kept(finished = 1_000 * MB)
        val hidden = Task.Job.Media(DownloadPreferences(hiddenFolder = true))
        queue.downloader.enqueue(film(5).copy(job = hidden))

        queue.finish(1, full)

        assertEquals(
            WaitingForSpace(1_050 * MB, missing = 950 * MB, isOnCard = true),
            queue.stateOf(1),
        )
        assertTrue(queue.isWaiting(4))
        assertEquals(listOf("2", "3", "5"), queue.runner.activeIds)

        // Whoever takes the card out gets it on the phone.
        queue.spaceMeter.free = FreeSpace(phone = 50_000 * MB)
        queue.downloader.lookForSpace()
        queue.finish(2)
        assertEquals(listOf("3", "5", "1"), queue.runner.activeIds)
    }

    // Live streams

    private fun TestScope.recording(free: Long): TestQueue {
        val queue = TestQueue(this)
        queue.spaceMeter.free = FreeSpace(free)
        queue.enqueue(1)
        val updates = queue.runner.latest(1).updates
        val stream = MediaStream("18", "mp4", "avc1.42001E", "mp4a.40.2")
        updates.found(MediaInfo(streams = listOf(stream), isLive = true))
        backgroundScope.launch { updates.awaitStop() }
        runCurrent()
        return queue
    }

    @Test
    fun `a recording waits for room and goes on`() = runTest {
        val queue = recording(free = 100 * MB)

        queue.finish(1, full)
        assertTrue(queue.isWaiting(1))
        assertTrue(queue.taskOf(1)!!.hasUnsavedRecording)

        makeRoom(queue, 50_000 * MB)
        assertEquals(listOf("1"), queue.runner.activeIds)
        assertTrue(queue.taskOf(1)!!.isRecording)
    }

    @Test
    fun `a recording that waits for room can be saved instead`() = runTest {
        val queue = recording(free = 100 * MB)
        queue.finish(1, full)

        queue.downloader.cancel("1")
        runCurrent()

        assertEquals(Task.Recording.Stopped, queue.taskOf(1)!!.recording)
        assertEquals("It does not need room for more", listOf("1"), queue.runner.activeIds)
        queue.finish(1)
        assertFalse(queue.taskOf(1)!!.hasUnsavedRecording)
    }

    @Test
    fun `what is left of a recording waits until it can be saved`() = runTest {
        val queue = recording(free = 100 * MB)
        queue.downloader.cancel("1")
        runCurrent()

        queue.finish(1, full)
        assertTrue(queue.isWaiting(1))
        assertTrue(queue.taskOf(1)!!.hasUnsavedRecording)

        queue.downloader.cancel("1")
        runCurrent()
        assertTrue("It stays until it is saved", queue.taskOf(1)!!.hasUnsavedRecording)
        assertFalse(queue.isWaiting(1))
    }

    private companion object {
        const val MB = 1_000_000L
    }
}
