package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the queue does while the programs are unpacked, and if Python does not start with them. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloaderSetupTest {
    private val notStarted = failure(ErrorCategory.PythonDoesNotStart)
    private val stillNotStarted = failure(ErrorCategory.PythonStillDoesNotStart)
    private val settingUp = Progress(Progress.Stage.SettingUp)

    private val buttons: Map<String, (Downloader) -> Unit> =
        mapOf(
            "retry" to { it.restart("1") },
            "resume all" to { it.restartAll(it.tasks.value) },
            "install" to { it.updateAndRestart("1") },
        )

    @Test
    fun `every way to try again is a real second try`() = runTest {
        for ((name, tap) in buttons) for (failure in listOf(notStarted, stillNotStarted)) {
            val queue = TestQueue(this)
            queue.enqueue(1)
            queue.finish(1, failure)
            assertFalse(name, queue.repair.mayUnpack)

            tap(queue.downloader)

            assertTrue(name, queue.repair.mayUnpack)
        }
    }

    @Test
    fun `nothing is unpacked because of any other error`() = runTest {
        for ((name, tap) in buttons) for (category in ErrorCategory.entries) {
            val queue = TestQueue(this)
            queue.enqueue(1)
            queue.finish(1, failure(category))
            if (queue.stateOf(1) !is TaskState.Failed) continue

            tap(queue.downloader)

            val isAboutPython =
                category in listOf(notStarted, stillNotStarted).map { it.error.category }
            assertEquals("$name after $category", isAboutPython, queue.repair.mayUnpack)
        }
    }

    // It uses the same Python.
    @Test
    fun `the same goes for gallery-dl`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)
        queue.finish(1, failure(ErrorCategory.PythonDoesNotStart, Tool.GalleryDl))

        queue.downloader.restart("1")

        assertTrue(queue.galleryDlRepair.mayUnpack)
    }

    // The button of a notification can be the reason why the app starts at all.
    @Test
    fun `a button that comes before the tasks counts as well`() = runTest {
        val store = FakeTaskStore(listOf(task(1, TaskState.Failed(notStarted.error))))
        val queue = TestQueue(this, store, isRead = false)

        queue.downloader.restart("1")
        assertFalse(queue.repair.mayUnpack)
        runCurrent()

        assertTrue(queue.repair.mayUnpack)
        assertEquals(TaskState.LookingUp, queue.stateOf(1))
    }

    // Somebody may have installed Selkie again, as the error says.
    @Test
    fun `after the app was closed, trying again is worth it once more`() = runTest {
        val failed = TaskState.Failed(stillNotStarted.error)
        val queue = TestQueue(this, FakeTaskStore(listOf(task(1, failed))))

        assertEquals(TaskState.Failed(notStarted.error), queue.stateOf(1))
    }

    @Test
    fun `says why a download does not begin while everything is unpacked`() = runTest {
        val queue = TestQueue(this)
        val progress = queue.downloader.progress
        queue.enqueue(1)

        queue.isSettingUp.value = true
        runCurrent()
        assertEquals(mapOf("1" to settingUp), progress.value)
        queue.enqueue(2)
        assertEquals(mapOf("1" to settingUp, "2" to settingUp), progress.value)

        // Without it, the screen would go on showing the last thing that it knows.
        queue.isSettingUp.value = false
        runCurrent()
        assertEquals(mapOf("1" to Progress(), "2" to Progress()), progress.value)
    }

    @Test
    fun `says it again if everything is unpacked for the same download once more`() = runTest {
        val queue = TestQueue(this)
        queue.enqueue(1)

        repeat(2) {
            for (isSettingUp in listOf(true, false)) {
                queue.isSettingUp.value = isSettingUp
                runCurrent()
                val expected = if (isSettingUp) settingUp else Progress()
                assertEquals(expected, queue.downloader.progress.value["1"])
            }
        }
        queue.finish(1, notStarted)
        assertNull(queue.downloader.progress.value["1"])
    }

    @Test
    fun `what a download says itself stays`() = runTest {
        val queue = TestQueue(this)
        val half = Progress(fraction = 0.5f)
        queue.enqueue(1, 2)
        queue.runner.latest(1).updates.progress(half)

        queue.isSettingUp.value = true
        runCurrent()
        assertEquals(half, queue.downloader.progress.value["1"])

        // It has begun although the setup says that it is not done yet.
        queue.runner.latest(2).updates.progress(half)
        queue.isSettingUp.value = false
        runCurrent()
        assertEquals(half, queue.downloader.progress.value["2"])
    }
}
