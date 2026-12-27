package app.brokoli5191.selkie.ui.log

import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskRunner
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.errors.ErrorCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class LogViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var queue: TestQueue
    private lateinit var logs: TaskLogs
    private lateinit var viewModel: LogViewModel

    @After fun tearDown() = Dispatchers.resetMain()

    /** With one download that runs and a page that shows its log. */
    private fun runLogTest(taskId: String = "1", test: suspend TestScope.() -> Unit) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        queue = TestQueue(this)
        logs = TaskLogs(folder.root)
        queue.enqueue(1)
        viewModel = LogViewModel(taskId, queue.downloader, logs, dispatcher)
        backgroundScope.launch { viewModel.text.collect {} }
        backgroundScope.launch { viewModel.task.collect {} }
        backgroundScope.launch { viewModel.progress.collect {} }
        runCurrent()
        test()
    }

    private val shown: List<String>?
        get() = viewModel.text.value?.rows

    @Test
    fun `shows what is printed as it comes`() = runLogTest {
        assertEquals(emptyList<String>(), shown)

        val log = logs.open("1")
        log.add("one")
        runCurrent()
        assertEquals(listOf("one"), shown)

        log.add("two")
        advanceTimeBy(500)
        assertEquals(listOf("one", "two"), shown)
        assertEquals(0, viewModel.text.value?.first)
    }

    @Test
    fun `the log is still there when the download is over`() = runLogTest {
        logs.open("1").use {
            it.add("one")
            runCurrent()
        }
        advanceTimeBy(500)

        assertEquals(listOf("one"), shown)
    }

    @Test
    fun `a new attempt has a new log`() = runLogTest {
        logs.open("1").use {
            it.add("one")
            runCurrent()
        }
        advanceTimeBy(500)
        logs.delete("1")
        val log = logs.open("1")
        runCurrent()
        assertEquals(emptyList<String>(), shown)

        log.add("two")
        advanceTimeBy(500)
        assertEquals(listOf("two"), shown)
    }

    @Test
    fun `a second program goes on with the log of the first one`() = runLogTest {
        for (program in listOf("yt-dlp", "gallery-dl")) {
            logs.open("1").use {
                it.add(program)
                runCurrent()
            }
            advanceTimeBy(500)
        }

        assertEquals(listOf("yt-dlp", "gallery-dl"), shown)
    }

    @Test
    fun `an error that came before the first line is shown as well`() = runLogTest {
        val message = "java.io.IOException: No space left\nCaused by: ENOSPC"
        val error = TaskError.of(ErrorCategory.Unknown, message, TaskError.Step.Download)
        queue.finish(1, TaskRunner.Result.Failed(error))

        assertEquals(message.lines(), shown)
    }

    @Test
    fun `an error without a message is no line`() = runLogTest {
        val error = TaskError.of(ErrorCategory.Unknown, " ", TaskError.Step.Download)
        queue.finish(1, TaskRunner.Result.Failed(error))

        assertEquals(emptyList<String>(), shown)
    }

    @Test
    fun `knows how the download is doing`() = runLogTest {
        val progress = Progress(fraction = 0.5f)
        queue.runner.latest(1).updates.progress(progress)
        runCurrent()

        assertEquals("1", viewModel.task.value?.id)
        assertEquals(progress, viewModel.progress.value)
    }

    @Test
    fun `cancels and starts again`() = runLogTest {
        viewModel.cancel()
        runCurrent()
        assertEquals(TaskState.Canceled(), queue.stateOf(1))

        viewModel.restart()
        runCurrent()
        assertEquals(TaskState.LookingUp, viewModel.task.value?.state)
    }

    @Test
    fun `there may be nothing to show`() =
        runLogTest(taskId = "2") {
            assertNull(viewModel.task.value)
            assertEquals(emptyList<String>(), shown)
        }
}
