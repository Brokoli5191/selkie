package app.brokoli5191.selkie.ui.sheet

import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.database.CommandDao
import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.FakeConnections
import app.brokoli5191.selkie.download.FakeYtDlp
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SheetViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private val link = "https://example.com/1"
    private val otherLink = "https://example.com/2"
    private val settings = fakeSettings()
    private val songs = CommandTemplate(id = 1, name = "Songs", template = "-x")
    private val covers = CommandTemplate(id = 2, name = "Covers", template = "--write-thumbnail")

    /** The answers of yt-dlp by link. A lookup waits until its answer is there. */
    private val answers = mutableMapOf<String, CompletableDeferred<ProcessOutput>>()
    private val canceled = mutableListOf<String>()
    private val ytDlp = FakeYtDlp { arguments, _ ->
        val url = arguments.last()
        try {
            answerTo(url).await()
        } catch (e: CancellationException) {
            canceled += url
            throw e
        }
    }
    private lateinit var queue: TestQueue
    private lateinit var viewModel: SheetViewModel

    @After fun tearDown() = Dispatchers.resetMain()

    private fun runSheetTest(
        vararg templates: CommandTemplate,
        test: suspend TestScope.() -> Unit,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        queue = TestQueue(this)
        viewModel = newViewModel(dispatcher, FakeCommandDao(*templates))
        runCurrent()
        test()
    }

    private fun newViewModel(dispatcher: CoroutineDispatcher, commands: CommandDao) =
        SheetViewModel(
            lookup =
                MediaLookup(
                    ytDlp = ytDlp,
                    arguments = YtDlpArguments("certificates") { false },
                    connections = FakeConnections(),
                    folder = folder.root,
                    dispatcher = dispatcher,
                ),
            downloader = queue.downloader,
            settings = settings,
            downloadSettings =
                DownloadSettings(
                    settings,
                    CookieStore(ApplicationProvider.getApplicationContext()),
                    File(folder.root, "archive"),
                ),
            commands = commands,
        )

    private fun TestScope.open(vararg links: String) {
        viewModel.open(links.asList())
        runCurrent()
    }

    private fun answerTo(url: String) = answers.getOrPut(url) { CompletableDeferred() }

    private fun TestScope.answer(output: ProcessOutput, url: String = link) {
        answerTo(url).complete(output)
        runCurrent()
    }

    private fun foundVideo(title: String = "Otters", formats: String = VIDEO) =
        ProcessOutput(
            0,
            """{"_type": "video", "id": "1", "title": "$title", "ext": "mp4", "webpage_url": "$link",
                "requested_formats": [$formats], "formats": [$formats]}""",
        )

    private fun foundPlaylist() =
        ProcessOutput(
            0,
            """{"_type": "playlist", "title": "Mix", "original_url": "$link", "entries": [
                {"_type": "url", "id": "1", "title": "A", "url": "https://example.com/a"},
                {"_type": "url", "id": "2", "title": "B", "url": "https://example.com/b"}]}""",
        )

    /** The entries are complete, they do not lead to pages of their own. */
    private fun foundPost() =
        ProcessOutput(
            0,
            """{"_type": "playlist", "title": "Two otters", "original_url": "$link", "entries": [
                {"id": "1", "title": "A", "url": "https://example.com/a.mp4"},
                {"id": "2", "title": "B", "url": "https://example.com/b.mp4"}]}""",
        )

    private fun failed(message: String) = ProcessOutput(1, stderr = "ERROR: $message\n")

    private val state: SheetState
        get() = viewModel.state.value

    private val title: String?
        get() = (state.answer as? Answer.Media)?.info?.title

    private val tasks: List<Task>
        get() = queue.downloader.tasks.value

    @Test
    fun `without a link the sheet asks for one`() = runSheetTest {
        open()

        assertEquals(Step.Links, state.step)
        assertTrue(ytDlp.calls.isEmpty())
    }

    @Test
    fun `shows what is behind a link as soon as it is known`() = runSheetTest {
        open(link)
        assertEquals(Step.Options, state.step)
        assertEquals(Answer.Loading, state.answer)

        answer(foundVideo("Otters"))

        assertEquals("Otters", title)
    }

    @Test
    fun `asks nobody if there is nothing to show`() =
        runSheetTest(songs) {
            open(link, otherLink)
            assertEquals(Answer.None, state.answer)

            settings[Behavior.Preview] = false
            open(link)
            assertEquals(Answer.None, state.answer)

            settings[Behavior.Preview] = true
            settings[Behavior.Commands] = true
            settings[Memory.LastType] = DownloadKind.Command
            open(link)
            assertEquals(DownloadKind.Command, state.kind)
            assertEquals(Answer.None, state.answer)
            assertTrue(ytDlp.calls.isEmpty())
        }

    @Test
    fun `a song without a picture is downloaded as a song`() = runSheetTest {
        open(link)
        answer(foundVideo(formats = SOUND))

        assertEquals(DownloadKind.Audio, state.kind)
    }

    @Test
    fun `asking again after an error can help`() = runSheetTest {
        open(link)
        answer(failed("[example] 1: This video is DRM protected"))
        assertEquals(ErrorCategory.Drm, (state.answer as Answer.Failed).error.category)

        answers[link] = CompletableDeferred(foundVideo("Otters"))
        viewModel.ask()
        runCurrent()

        assertEquals("Otters", title)
    }

    @Test
    fun `closing the sheet stops the lookup`() = runSheetTest {
        open(link)

        viewModel.close()
        answer(foundVideo())

        assertEquals(listOf(link), canceled)
        assertEquals(SheetState(), state)
    }

    @Test
    fun `an answer that is on its way while the sheet closes is ignored`() = runSheetTest {
        open(link)

        answerTo(link).complete(foundVideo())
        viewModel.close()
        runCurrent()

        assertEquals(SheetState(), state)
    }

    @Test
    fun `another link takes the place of the first one`() = runSheetTest {
        open(link)

        open(otherLink)
        answer(foundVideo("Otters"))
        answer(foundVideo("Puffins"), otherLink)

        assertEquals(listOf(link), canceled)
        assertEquals(listOf(otherLink), state.links)
        assertEquals("Puffins", title)
    }

    @Test
    fun `downloads without waiting for the answer`() = runSheetTest {
        settings[Formats.MaxResolution] = Resolution.P720
        open(link)

        viewModel.download()
        runCurrent()

        val preferences = (tasks.single().job as Task.Job.Media).preferences
        assertEquals(link, tasks.single().url)
        assertEquals(MediaType.Video, preferences.type)
        assertEquals(Resolution.P720, preferences.resolution)
        assertEquals(listOf(link), canceled)
        assertTrue(state.isDone)
    }

    @Test
    fun `the queue knows from the start what the sheet has found out`() = runSheetTest {
        open(link)
        answer(foundVideo("Otters"))

        viewModel.download()

        assertEquals("Otters", tasks.single().info.title)
        assertEquals(listOf("18"), tasks.single().info.streams.map { it.formatId })
    }

    @Test
    fun `another format in the settings makes the suggestion worthless`() = runSheetTest {
        open(link)
        answer(foundVideo("Otters"))
        assertTrue(viewModel.willTakeSuggestion(state))

        settings[Formats.MaxResolution] = Resolution.P360

        assertFalse(viewModel.willTakeSuggestion(state))
        viewModel.download()
        assertEquals("Otters", tasks.single().info.title)
        assertTrue(tasks.single().info.streams.isEmpty())
    }

    @Test
    fun `a second tap while the sheet slides out does not count`() = runSheetTest {
        open(link)

        viewModel.download()
        viewModel.download()

        assertEquals(1, tasks.size)
    }

    @Test
    fun `the sheet does not come back after a rotation if everything is done`() = runSheetTest {
        open(link)
        viewModel.forgetIfDone()
        assertEquals(Step.Options, state.step)

        viewModel.download()
        viewModel.forgetIfDone()

        assertEquals(SheetState(), state)
    }

    @Test
    fun `several links become one task each`() = runSheetTest {
        open(link, otherLink)

        viewModel.download()

        assertEquals(listOf(link, otherLink), tasks.map { it.url })
        assertEquals(2, tasks.map { it.id }.toSet().size)
    }

    @Test
    fun `looks at the last link that is left`() = runSheetTest {
        open(link, otherLink)

        viewModel.remove(link)
        runCurrent()
        answer(foundVideo("Puffins"), otherLink)

        assertEquals(listOf(otherLink), state.links)
        assertEquals("Puffins", title)
    }

    @Test
    fun `the last link stays`() = runSheetTest {
        open(link, otherLink)

        // The row of the second one can still be there when somebody taps twice.
        viewModel.remove(link)
        viewModel.remove(otherLink)

        assertEquals(listOf(otherLink), state.links)
    }

    @Test
    fun `going back to the links without a change keeps the answer`() = runSheetTest {
        open(link)
        answer(foundVideo("Otters"))

        viewModel.editLinks()
        viewModel.take(listOf(link))
        runCurrent()

        assertEquals("Otters", title)
        assertEquals(1, ytDlp.calls.size)
    }

    @Test
    fun `a command runs once with all its links`() =
        runSheetTest(songs, covers) {
            settings[Behavior.Commands] = true
            settings[Behavior.Template] = covers.id
            open(link, otherLink)

            viewModel.choose(DownloadKind.Command)
            viewModel.download()

            assertEquals("$link\n$otherLink", tasks.single().url)
            assertEquals(Task.Job.Command(covers), tasks.single().job)
        }

    @Test
    fun `there is no command without a template`() = runSheetTest {
        settings[Behavior.Commands] = true
        settings[Memory.LastType] = DownloadKind.Command

        open(link)
        assertEquals(DownloadKind.Video, state.kind)

        viewModel.downloadAtOnce(listOf(link))
        assertTrue(tasks.single().job is Task.Job.Media)
    }

    @Test
    fun `the sheet can be faster than the templates`() {
        settings[Behavior.Commands] = true
        settings[Memory.LastType] = DownloadKind.Command
        for ((commands, kind) in
            listOf(
                FakeCommandDao(songs) to DownloadKind.Command,
                FakeCommandDao() to DownloadKind.Video,
            )) {
            runSheetTest {
                viewModel = newViewModel(StandardTestDispatcher(testScheduler), commands)
                viewModel.open(listOf(link))
                assertEquals(DownloadKind.Command, state.kind)

                runCurrent()

                assertEquals(kind, state.kind)
            }
        }
    }

    @Test
    fun `a command does not need the sheet either`() =
        runSheetTest(songs, covers) {
            settings[Behavior.Commands] = true
            settings[Behavior.Template] = covers.id
            settings[Memory.LastType] = DownloadKind.Command

            viewModel.downloadAtOnce(listOf(link))

            assertEquals(Task.Job.Command(covers), tasks.single().job)
        }

    @Test
    fun `looks at the link as soon as it is not for a command any more`() =
        runSheetTest(songs) {
            settings[Behavior.Commands] = true
            settings[Memory.LastType] = DownloadKind.Command
            open(link)
            assertTrue(ytDlp.calls.isEmpty())

            viewModel.choose(DownloadKind.Audio)
            answer(foundVideo("Otters"))

            assertEquals("Otters", title)
            assertTrue("--extract-audio" in ytDlp.calls.single())
        }

    @Test
    fun `begins with what was downloaded last`() = runSheetTest {
        open(link)
        assertEquals(DownloadKind.Video, state.kind)
        viewModel.choose(DownloadKind.Audio)
        viewModel.download()

        open(otherLink)
        assertEquals(DownloadKind.Audio, state.kind)

        settings[Formats.Start] = StartType.Video
        open(otherLink)
        assertEquals(DownloadKind.Video, state.kind)
    }

    @Test
    fun `forgets the last command when there are no commands any more`() =
        runSheetTest(songs) {
            settings[Memory.LastType] = DownloadKind.Command

            open(link)

            assertEquals(DownloadKind.Video, state.kind)
        }

    @Test
    fun `a saved link stays until it is downloaded`() = runSheetTest {
        open(link)
        viewModel.saveForLater()
        assertTrue(state.isDone)
        assertTrue(tasks.isEmpty())

        open(link, otherLink)
        viewModel.saveForLater()
        assertEquals(listOf(link, otherLink), settings[Memory.SavedLinks])

        open(link)
        viewModel.download()
        assertEquals(listOf(otherLink), settings[Memory.SavedLinks])
    }

    @Test
    fun `downloads the chosen videos of a playlist`() = runSheetTest {
        open(link)
        answer(foundPlaylist())

        viewModel.showPlaylist()
        assertEquals(Step.Playlist, state.step)
        assertEquals(1, ytDlp.calls.size)
        viewModel.download(positions = listOf(2))

        assertEquals("https://example.com/b", tasks.single().url)
        assertEquals("B", tasks.single().info.title)
    }

    @Test
    fun `a post with several videos is downloaded as a whole`() = runSheetTest {
        open(link)
        answer(foundPost())

        viewModel.download()

        assertEquals(link, tasks.single().url)
        assertEquals("Two otters", tasks.single().info.title)
        assertNull((tasks.single().job as Task.Job.Media).item)
    }

    @Test
    fun `looks for the playlist around a video only on demand`() = runSheetTest {
        open(link)
        answer(foundVideo("Otters"))
        answers[link] = CompletableDeferred(foundPlaylist())

        viewModel.showPlaylist()
        runCurrent()

        assertEquals(listOf(false, true), ytDlp.calls.map { "--yes-playlist" in it })
        assertTrue(state.playlist is Answer.Playlist)

        // Going back leads to the video again.
        viewModel.back()
        assertEquals(Step.Options, state.step)
        assertEquals("Otters", title)
    }

    @Test
    fun `the page with the formats asks if nobody has asked before`() = runSheetTest {
        settings[Behavior.Preview] = false
        open(link)

        viewModel.showFormats()
        answer(foundVideo("Otters"))

        assertEquals(Step.Formats, state.step)
        assertEquals("Otters", title)
    }

    @Test
    fun `downloads what was picked by hand`() = runSheetTest {
        open(link)
        viewModel.showFormats()
        viewModel.download(FormatChoice(emptyList()))
        assertTrue("There is nothing to pick from yet", tasks.isEmpty())

        answer(foundVideo("Otters", formats = "$VIDEO, $SOUND"))
        val sound = (state.answer as Answer.Media).info.formats.orEmpty().last()
        viewModel.download(FormatChoice(listOf(sound), title = "Puffins"))

        val preferences = (tasks.single().job as Task.Job.Media).preferences
        assertEquals("140", preferences.formatId)
        assertEquals("Puffins", preferences.title)
        assertEquals(MediaType.Audio, preferences.type)
        assertTrue(state.isDone)
    }

    @Test
    fun `subtitles picked by hand are treated as the settings say`() = runSheetTest {
        settings[Subtitles.Embed] = true
        open(link)
        answer(foundVideo("Otters", formats = "$VIDEO, $SOUND"))

        viewModel.download(FormatChoice(emptyList(), subtitles = listOf("de")))

        val preferences = (tasks.single().job as Task.Job.Media).preferences
        assertEquals("de", preferences.subtitles?.languages)
        assertEquals(true, preferences.subtitles?.embed)
        assertTrue(preferences.mergeToMkv)
    }

    @Test
    fun `downloads at once for somebody who does not want to be asked`() = runSheetTest {
        settings[Memory.LastType] = DownloadKind.Audio

        viewModel.downloadAtOnce(listOf(link, otherLink))

        assertEquals(listOf(link, otherLink), tasks.map { it.url })
        val media = tasks.first().job as Task.Job.Media
        assertEquals(MediaType.Audio, media.preferences.type)
        assertTrue(ytDlp.calls.isEmpty())
    }

    private companion object {
        const val VIDEO =
            """{"format_id": "18", "ext": "mp4", "vcodec": "avc1", "acodec": "mp4a", "width": 640,
                "height": 360}"""
        const val SOUND =
            """{"format_id": "140", "ext": "m4a", "vcodec": "none", "acodec": "mp4a"}"""
    }
}
