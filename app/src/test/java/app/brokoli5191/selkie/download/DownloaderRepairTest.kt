package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the queue does when yt-dlp is too old for a website. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderRepairTest {
    private val broken = failure(ErrorCategory.ExtractorBroken)
    private val updating = TaskState.Updating(broken.error)
    private val failed = TaskState.Failed(broken.error)
    private val missing = failure(ErrorCategory.ComponentMissing, Tool.GalleryDl)

    private fun TestScope.queueWithRepair() = TestQueue(this).apply { repair.isAllowed = true }

    private fun TestScope.finishUpdate(queue: TestQueue, version: String?) {
        queue.repair.finish(version)
        runCurrent()
    }

    @Test
    fun `a task tries again with a newer yt-dlp`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1)

        queue.finish(1, broken)
        assertEquals(updating, queue.stateOf(1))
        assertTrue(queue.runner.active.isEmpty())

        finishUpdate(queue, "2")
        assertEquals(listOf("1"), queue.runner.activeIds)
        queue.finish(1)
        assertEquals(TaskState.Completed(listOf("/video.mp4")), queue.stateOf(1))
    }

    @Test
    fun `an update has to wait until nobody uses the old yt-dlp`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1, 2)

        queue.finish(1, broken)
        assertEquals(updating.copy(isWaiting = true), queue.stateOf(1))

        queue.finish(2)
        assertEquals(updating, queue.stateOf(1))
    }

    @Test
    fun `gallery-dl has an update of its own and waits for nobody`() = runTest {
        val outdated = failure(ErrorCategory.ExtractorBroken, Tool.GalleryDl)
        val queue = TestQueue(this)
        queue.galleryDlRepair.isAllowed = true
        queue.enqueue(1, 2)

        queue.finish(1, outdated)
        assertEquals(TaskState.Updating(outdated.error), queue.stateOf(1))
        assertEquals(0, queue.repair.updates)
        queue.galleryDlRepair.finish("2")
        runCurrent()

        assertEquals(listOf("2", "1"), queue.runner.activeIds)
    }

    @Test
    fun `nobody gets gallery-dl without asking for it`() = runTest {
        val queue = queueWithRepair()
        queue.galleryDlRepair.isAllowed = true
        queue.enqueue(1)

        queue.finish(1, missing)

        assertEquals(TaskState.Failed(missing.error), queue.stateOf(1))
        assertEquals(0, queue.galleryDlRepair.updates)
    }

    @Test
    fun `a download goes on once gallery-dl is installed`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.finish(1, missing)

        queue.downloader.updateAndRestart("1")
        runCurrent()
        assertEquals(TaskState.Updating(missing.error, isWanted = true), queue.stateOf(1))
        assertEquals(0, queue.repair.updates)
        queue.galleryDlRepair.finish("1.32.23")
        runCurrent()

        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `without gallery-dl there is nothing to try again with`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.finish(1, missing)

        repeat(2) {
            queue.downloader.updateAndRestart("1")
            runCurrent()
            queue.galleryDlRepair.finish(null)
            runCurrent()

            val error = queue.galleryDlRepair.problem
            assertEquals(TaskState.Failed(error), queue.stateOf(1))
            assertEquals(Remedy.InstallComponent, error.remedy)
        }
        assertEquals(1, queue.runner.runs.size)
    }

    @Test
    fun `there is no third attempt`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1)
        queue.finish(1, broken)
        finishUpdate(queue, "2")

        queue.finish(1, broken)

        assertEquals(failed, queue.stateOf(1))
        assertEquals(2, queue.runner.runs.size)
        assertEquals(1, queue.repair.updates)
    }

    @Test
    fun `without a newer version there is no point in trying again`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1)
        queue.finish(1, broken)

        finishUpdate(queue, "1")

        assertEquals(failed, queue.stateOf(1))
        assertTrue(queue.taskOf(1)!!.wasRepaired)
        assertEquals(1, queue.runner.runs.size)
    }

    @Test
    fun `an update that fails leaves the first error`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1)
        queue.finish(1, broken)

        finishUpdate(queue, null)

        assertEquals(failed, queue.stateOf(1))
        assertFalse(queue.taskOf(1)!!.wasRepaired)
        assertEquals(1, queue.runner.runs.size)
    }

    @Test
    fun `an error that may have other reasons is worth an update too`() = runTest {
        val unclear = failure(ErrorCategory.Unknown).error.copy(mayBeOutdated = true)
        val queue = queueWithRepair()
        queue.enqueue(1)

        queue.finish(1, TaskRunner.Result.Failed(unclear))
        assertEquals(TaskState.Updating(unclear), queue.stateOf(1))
        finishUpdate(queue, "2")
        assertEquals(listOf("1"), queue.runner.activeIds)

        queue.finish(1, TaskRunner.Result.Failed(unclear))
        assertEquals("Only once", TaskState.Failed(unclear), queue.stateOf(1))
        assertEquals(1, queue.repair.updates)
    }

    @Test
    fun `nothing else leads to an update`() = runTest {
        for (category in ErrorCategory.entries - ErrorCategory.ExtractorBroken) {
            val queue = queueWithRepair()
            queue.enqueue(1)

            queue.finish(1, failure(category))
            testScheduler.advanceTimeBy(5_000)

            // The proxy may be in the network at home.
            val isWorthWaiting =
                category == ErrorCategory.Network || category == ErrorCategory.ProxyUnreachable
            val state =
                if (isWorthWaiting) TaskState.WaitingForNetwork(TaskState.Reason.NoAnswer)
                else TaskState.Failed(failure(category).error)
            assertEquals(state, queue.stateOf(1))
            assertEquals(0, queue.repair.updates)
        }
    }

    @Test
    fun `fails at once if no update is allowed`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        queue.finish(1, broken)

        assertEquals(failed, queue.stateOf(1))
        assertFalse(queue.taskOf(1)!!.wasRepaired)
        assertEquals(0, queue.repair.updates)
    }

    @Test
    fun `tasks that fail together wait for the same update`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1, 2, 3)
        queue.finish(1, broken)
        queue.finish(3, broken)
        assertEquals(listOf("2"), queue.runner.activeIds)

        finishUpdate(queue, "2")

        assertEquals(1, queue.repair.updates)
        assertEquals(listOf("2", "1", "3"), queue.runner.activeIds)
    }

    @Test
    fun `whoever began with the old version needs no update of its own`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.repair.version = "2"

        queue.finish(1, broken)

        assertEquals(listOf("1"), queue.runner.activeIds)
        assertEquals(0, queue.repair.updates)
        queue.finish(1, broken)
        assertEquals(failed, queue.stateOf(1))
    }

    @Test
    fun `a yt-dlp that was only unpacked is no newer one`() = runTest {
        val queue = queueWithRepair()
        queue.repair.unpacks = "2"
        queue.enqueue(1)

        queue.finish(1, broken)
        finishUpdate(queue, "2")

        assertEquals(1, queue.repair.updates)
        assertEquals(failed, queue.stateOf(1))
        assertEquals(1, queue.runner.runs.size)
    }

    @Test
    fun `a task that is canceled during the update stays canceled`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1)
        queue.finish(1, broken)

        queue.downloader.cancel("1")
        runCurrent()
        finishUpdate(queue, "2")

        assertEquals(TaskState.Canceled(), queue.stateOf(1))
        assertEquals(1, queue.runner.runs.size)
    }

    @Test
    fun `a task that is removed during the update is gone`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1)
        queue.finish(1, broken)

        queue.downloader.remove("1")
        runCurrent()
        finishUpdate(queue, "2")

        assertNull(queue.stateOf(1))
        assertEquals(listOf("run 1", "stop 1", "clean up 1"), queue.runner.events)
    }

    @Test
    fun `goes on after the connection was lost during the update`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1)
        queue.finish(1, broken)

        queue.change(OFFLINE)
        testScheduler.advanceTimeBy(5_000)
        // Nobody has asked for the update. It may not even be allowed any more later on.
        assertEquals(TaskState.WaitingForNetwork(TaskState.Reason.Offline), queue.stateOf(1))
        queue.change(WIFI)

        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `whoever wants gallery-dl gets it once there is a network`() = runTest {
        val waiting = TaskState.WaitingForNetwork(TaskState.Reason.MobileData, missing.error)
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.finish(1, missing)
        queue.change(MOBILE_DATA)

        queue.downloader.updateAndRestart("1")
        runCurrent()
        assertEquals(waiting, queue.stateOf(1))
        queue.change(OFFLINE)
        testScheduler.advanceTimeBy(5_000)
        assertEquals(waiting.copy(reason = TaskState.Reason.Offline), queue.stateOf(1))
        queue.change(WIFI)

        assertEquals(TaskState.Updating(missing.error, isWanted = true), queue.stateOf(1))
        queue.galleryDlRepair.finish("1.32.23")
        runCurrent()
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    // An update waits until nobody uses the old yt-dlp any more, and a live stream can go on for
    // hours.
    @Test
    fun `tasks that wait for an update do not keep others from running`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1, 2, 3, 4, 5)

        queue.finish(2, broken)
        queue.finish(3, broken)

        assertEquals(updating.copy(isWaiting = true), queue.stateOf(2))
        assertEquals(listOf("1", "4", "5"), queue.runner.activeIds)
    }

    @Test
    fun `whoever asks for an update gets another attempt in any case`() = runTest {
        for ((version, isNewest) in listOf("2" to true, "1" to true, null to false)) {
            val queue = TestQueue(this)
            queue.enqueue(1)
            queue.finish(1, broken)

            queue.downloader.updateAndRestart("1")
            runCurrent()
            assertEquals(updating.copy(isWanted = true), queue.stateOf(1))
            finishUpdate(queue, version)

            assertEquals(listOf("1"), queue.runner.activeIds)
            queue.finish(1, broken)
            assertEquals(failed, queue.stateOf(1))
            assertEquals(isNewest, queue.taskOf(1)!!.wasRepaired)
        }
    }

    @Test
    fun `an update that somebody asked for begins although no task may start`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.finish(1, broken)
        queue.isHeld.value = true
        runCurrent()

        queue.downloader.updateAndRestart("1")
        runCurrent()
        assertEquals(1, queue.repair.updates)

        finishUpdate(queue, "2")
        assertEquals(TaskState.Queued, queue.stateOf(1))
        queue.isHeld.value = false
        runCurrent()
        assertEquals(listOf("1"), queue.runner.activeIds)
    }

    @Test
    fun `only a failed task can be repaired`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1, 2)
        queue.finish(1)
        queue.downloader.cancel("2")
        runCurrent()

        queue.downloader.updateAndRestart("1")
        queue.downloader.updateAndRestart("2")
        runCurrent()

        assertEquals(0, queue.repair.updates)
    }

    @Test
    fun `starting a task by hand gives it a new chance`() = runTest {
        val queue = queueWithRepair()
        queue.enqueue(1)
        queue.finish(1, broken)
        finishUpdate(queue, "2")
        queue.finish(1, broken)

        queue.downloader.restart("1")
        runCurrent()

        assertFalse(queue.runner.latest(1).task.wasRepaired)
    }

    @Test
    fun `whoever asks for an update gives the task all its chances back`() = runTest {
        val queue = TestQueue(this, FakeTaskStore(listOf(task(1, failed).copy(pauses = 3))))

        queue.downloader.updateAndRestart("1")
        runCurrent()
        finishUpdate(queue, "2")

        assertEquals(0, queue.runner.latest(1).task.pauses)
    }

    @Test
    fun `an update that was cut off by the end of the app has failed`() = runTest {
        val queue = TestQueue(this, FakeTaskStore(listOf(task(1, updating))))

        assertEquals(failed, queue.stateOf(1))
        assertTrue(queue.runner.runs.isEmpty())
    }

    @Test
    fun `a task can go on in spite of the archive`() = runTest {
        val queue = TestQueue(this)
        val command = Task.Job.Command(CommandTemplate(1, "Song", "-x"))
        queue.downloader.enqueue(listOf(task(1), task(2).copy(job = command)))
        for (id in 1..2) {
            runCurrent()
            queue.finish(id, failure(ErrorCategory.AlreadyInArchive))
            queue.downloader.restartInSpiteOfArchive("$id")
        }
        runCurrent()

        val job = queue.runner.latest(1).task.job as Task.Job.Media
        assertTrue(job.preferences.again)
        assertEquals(command.copy(again = true), queue.runner.latest(2).task.job)
    }
}
