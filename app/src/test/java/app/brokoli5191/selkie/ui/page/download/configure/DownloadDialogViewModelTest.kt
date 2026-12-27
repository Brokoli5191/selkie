package app.brokoli5191.selkie.ui.page.download.configure

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.ConnectionSettings
import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.FakeYtDlp
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskRunner
import app.brokoli5191.selkie.download.TaskStore
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.Action
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.SelectionState
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.SheetState
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.SheetValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadDialogViewModelTest {
    private object NoConnections : Connections {
        override suspend fun <T> use(block: suspend (ConnectionSettings) -> T): T =
            block(ConnectionSettings())
    }

    private object NoStore : TaskStore {
        override fun load(): List<Task> = emptyList()

        override fun save(tasks: List<Task>) = Unit
    }

    private object NoRunner : TaskRunner {
        override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result =
            error("The phone is offline")

        override suspend fun cleanUp(task: Task) = Unit
    }

    @get:Rule val folder = TemporaryFolder()

    private val preferences = DownloadPreferences(resolution = Resolution.P720)
    private val link = "https://example.com/1"
    private val otherLink = "https://example.com/2"

    /** The answers of yt-dlp by link. A lookup waits until its answer is there. */
    private val answers = mutableMapOf<String, CompletableDeferred<ProcessOutput>>()
    private val canceled = mutableListOf<String>()
    private val ytDlp = FakeYtDlp { arguments, _ ->
        val url = arguments.last()
        try {
            answerTo(url).await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            canceled += url
            throw e
        }
    }

    private lateinit var downloader: Downloader
    private lateinit var viewModel: DownloadDialogViewModel

    @Before fun setMain() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    private fun answerTo(url: String) = answers.getOrPut(url) { CompletableDeferred() }

    private fun foundVideo(title: String) =
        ProcessOutput(0, """{"_type": "video", "id": "1", "title": "$title", "ext": "mp4"}""")

    private fun foundPlaylist() =
        ProcessOutput(
            0,
            """{"_type": "playlist", "title": "Mix", "entries": [{"id": "1", "title": "A"}]}""",
        )

    private fun failed(message: String) = ProcessOutput(1, stderr = "ERROR: $message\n")

    private fun fetchFormats(url: String = link, audioOnly: Boolean = false) =
        Action.FetchFormats(url, audioOnly, preferences)

    private fun runViewModelTest(test: suspend TestScope.() -> Unit) = runTest {
        downloader =
            Downloader(
                scope = backgroundScope,
                runner = NoRunner,
                store = NoStore,
                networks = flowOf(NetworkState.Offline),
                mobileDataAllowed = flowOf(false),
                isHeld = flowOf(false),
                dispatcher = StandardTestDispatcher(testScheduler),
            )
        val lookup =
            MediaLookup(
                ytDlp = ytDlp,
                arguments = YtDlpArguments("certificates") { false },
                connections = NoConnections,
                folder = folder.root,
                dispatcher = StandardTestDispatcher(testScheduler),
            )
        viewModel = DownloadDialogViewModel(downloader, lookup)
        test()
    }

    private fun TestScope.post(action: Action) {
        viewModel.postAction(action)
        runCurrent()
    }

    private val sheet: SheetState
        get() = viewModel.sheetStateFlow.value

    private val isExpanded: Boolean
        get() = viewModel.sheetValueFlow.value == SheetValue.Expanded

    private val selection: SelectionState
        get() = viewModel.selectionStateFlow.value

    private val selectedTitle: String?
        get() = (selection as? SelectionState.FormatSelection)?.info?.title

    @Test
    fun `without a link the sheet asks for one`() = runViewModelTest {
        post(Action.ShowSheet())

        assertEquals(SheetState.InputUrl, sheet)
        assertTrue(isExpanded)
    }

    @Test
    fun `the formats of a video appear instead of the sheet`() = runViewModelTest {
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())
        assertEquals(SheetState.Loading, sheet)
        assertTrue(isExpanded)

        answerTo(link).complete(foundVideo("Clip"))
        runCurrent()

        assertEquals("Clip", selectedTitle)
        assertFalse(isExpanded)
        assertFalse(viewModel.isIdle)
    }

    @Test
    fun `the entries of a playlist appear instead of the sheet`() = runViewModelTest {
        post(Action.ShowSheet(listOf(link)))
        post(Action.FetchPlaylist(link, preferences))
        answerTo(link).complete(foundPlaylist())
        runCurrent()

        val playlist = (selection as SelectionState.PlaylistSelection).result
        assertEquals("Mix", playlist.title)
        assertFalse(isExpanded)
        assertTrue("--yes-playlist" in ytDlp.calls.single())
    }

    @Test
    fun `looking for formats of music asks for music`() = runViewModelTest {
        post(fetchFormats(audioOnly = true))
        assertTrue("--extract-audio" in ytDlp.calls.last())

        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats(audioOnly = false))
        assertFalse("--extract-audio" in ytDlp.calls.last())
    }

    @Test
    fun `closing the selection leaves nothing behind`() = runViewModelTest {
        answerTo(link).complete(foundVideo("Clip"))
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())

        post(Action.Reset)

        assertEquals(SelectionState.Idle, selection)
        assertTrue(viewModel.isIdle)
    }

    @Test
    fun `an error is explained in the sheet`() = runViewModelTest {
        answerTo(link).complete(failed("[example] 1: This video is DRM protected"))
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())

        val error = (sheet as SheetState.Error).error
        assertEquals(ErrorCategory.Drm, error.category)
        assertEquals("[example] 1: This video is DRM protected", error.message)
        assertTrue(isExpanded)
    }

    @Test
    fun `trying again after an error can work`() = runViewModelTest {
        answerTo(link).complete(failed("[example] 1: Unable to download webpage: timed out"))
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())
        val error = sheet as SheetState.Error
        answers[link] = CompletableDeferred(foundVideo("Clip"))

        post(error.action)

        assertEquals("Clip", selectedTitle)
        assertFalse(isExpanded)
    }

    @Test
    fun `hiding the sheet stops the lookup`() = runViewModelTest {
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())

        post(Action.HideSheet)

        assertEquals(listOf(link), canceled)
        assertTrue(viewModel.isIdle)
    }

    @Test
    fun `an answer after hiding the sheet is ignored`() = runViewModelTest {
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())

        // The answer is on its way when the user taps.
        answerTo(link).complete(foundVideo("Clip"))
        post(Action.HideSheet)

        assertEquals(SelectionState.Idle, selection)
        assertTrue(viewModel.isIdle)
    }

    @Test
    fun `a link that is shared during a lookup takes its place`() = runViewModelTest {
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())

        post(Action.ShowSheet(listOf(otherLink)))
        answerTo(link).complete(foundVideo("Clip"))
        runCurrent()

        assertEquals(listOf(link), canceled)
        assertEquals(SheetState.Configure(listOf(otherLink)), sheet)
        assertTrue(isExpanded)
        assertEquals(SelectionState.Idle, selection)
    }

    @Test
    fun `a link that is shared after an error takes its place`() = runViewModelTest {
        answerTo(link).complete(failed("nothing there"))
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())

        post(Action.ShowSheet(listOf(otherLink)))

        assertEquals(SheetState.Configure(listOf(otherLink)), sheet)
    }

    // The buttons still react for a moment while the sheet changes to the loading animation.
    @Test
    fun `after a double tap one cancel is enough`() = runViewModelTest {
        post(Action.ShowSheet(listOf(link)))
        post(fetchFormats())
        post(fetchFormats())

        post(Action.HideSheet)
        answerTo(link).complete(foundVideo("Clip"))
        runCurrent()

        assertEquals(SelectionState.Idle, selection)
        assertTrue(viewModel.isIdle)
    }

    @Test
    fun `several links become one task each`() = runViewModelTest {
        post(Action.ShowSheet(listOf(link, otherLink)))

        post(Action.DownloadWithPreset(listOf(link, otherLink), preferences))

        val tasks = downloader.tasks.value
        assertEquals(listOf(link, otherLink), tasks.map { it.url })
        assertTrue(tasks.all { it.job == Task.Job.Media(preferences) })
        assertEquals(2, tasks.map { it.id }.toSet().size)
        assertTrue(viewModel.isIdle)
    }

    @Test
    fun `a command runs once with all its links`() = runViewModelTest {
        val template = CommandTemplate(id = 1, name = "Songs", template = "-x")
        post(Action.ShowSheet(listOf(link)))

        post(Action.RunCommand("$link\n$otherLink", template))

        val task = downloader.tasks.value.single()
        assertEquals("$link\n$otherLink", task.url)
        assertEquals(Task.Job.Command(template), task.job)
        assertTrue(viewModel.isIdle)
    }
}
