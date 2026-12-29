package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What there is already of a download only goes if somebody wants that and can get it again. */
@OptIn(ExperimentalCoroutinesApi::class)
class UnfinishedFilesTest {
    private val canceled = task(1, TaskState.Canceled(0.4f))
    private val failed = task(2, TaskState.Failed(failure(ErrorCategory.StorageFull).error))

    /** Nobody can get a live stream a second time. */
    private val recording = task(3, TaskState.Canceled()).copy(recording = Task.Recording.Stopped)
    private val waiting = task(4, TaskState.WaitingForNetwork(TaskState.Reason.MobileData))
    private val stopped = FakeTaskStore(listOf(canceled, failed, recording))

    /** @return the IDs of all tasks that keep their files */
    private suspend fun TestQueue.startOver(): Set<String> {
        var staying = emptySet<String>()
        downloader.startOver { ids ->
            staying = ids()
            0
        }
        return staying
    }

    @Test
    fun `what has stopped begins anew, and nothing else loses its files`() = runTest {
        val queue = TestQueue(this, stopped)
        queue.enqueue(5, 6, 7, 8)
        queue.downloader.enqueue(waiting)
        queue.downloader.cancel("5")
        runCurrent()
        val before = queue.downloader.tasks.value

        val freed =
            queue.downloader.startOver { ids ->
                assertEquals(setOf("3", "4", "6", "7", "8"), ids())
                1_000
            }

        assertEquals(1_000L, freed)
        assertEquals(TaskState.Canceled(fraction = null), queue.stateOf(1))
        assertEquals(before.drop(1), queue.downloader.tasks.value.drop(1))
        assertEquals(listOf("6", "7", "4"), queue.runner.activeIds)
    }

    // yt-dlp has noted in its archive that it has them, and would not do anything.
    @Test
    fun `finished files that are gone are downloaded once more`() = runTest {
        val queue = TestQueue(this, stopped)
        queue.spaceMeter.kept["1"] = Kept(unfinished = 700, finished = 0)
        queue.spaceMeter.kept["2"] = Kept(unfinished = 0, finished = 900)

        queue.startOver()

        assertEquals(false, queue.taskOf(1)?.preferences?.again)
        assertEquals(true, queue.taskOf(2)?.preferences?.again)
    }

    @Test
    fun `nothing is deleted under a program that still runs`() = runTest {
        val queue = TestQueue(this)
        queue.runner.timeToStop = 3.seconds
        queue.enqueue(1)
        queue.downloader.cancel("1")

        assertEquals(emptySet<String>(), queue.startOver())
        assertTrue("stop 1" in queue.runner.events)

        queue.runner.timeToStop = 60.seconds
        queue.downloader.restart("1")
        runCurrent()
        queue.downloader.cancel("1")

        assertEquals(setOf("1"), queue.startOver())
    }

    @Test
    fun `whatever goes on in the meantime keeps its files`() = runTest {
        val queue = TestQueue(this, FakeTaskStore(listOf(canceled)))
        queue.runner.timeToStop = 3.seconds
        queue.enqueue(5)
        queue.downloader.cancel("5")
        val staying = async { queue.startOver() }
        advanceTimeBy(1.seconds)

        queue.downloader.restart("1")

        assertEquals(setOf("1"), staying.await())
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    @Test
    fun `only what has stopped leaves the list together`() = runTest {
        val queue = TestQueue(this, stopped)
        queue.enqueue(5)

        queue.downloader.removeStopped(setOf("1", "2", "3", "5", "gone"))
        runCurrent()

        assertEquals(listOf("3", "5"), queue.downloader.tasks.value.map(Task::id))
        assertEquals(listOf("run 5", "clean up 1", "clean up 2"), queue.runner.events)
    }
}
