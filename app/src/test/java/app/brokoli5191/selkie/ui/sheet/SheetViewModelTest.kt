package app.brokoli5191.selkie.ui.sheet

import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.cookies.CookieStore
import app.brokoli5191.selkie.database.CommandDao
import app.brokoli5191.selkie.database.FakeCommandDao
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.FakeConnections
import app.brokoli5191.selkie.download.FakeYtDlp
import app.brokoli5191.selkie.download.Format
import app.brokoli5191.selkie.download.FormatChoice
import app.brokoli5191.selkie.download.HOTSPOT
import app.brokoli5191.selkie.download.LinkLookup
import app.brokoli5191.selkie.download.LookupRetries
import app.brokoli5191.selkie.download.MOBILE_DATA
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaLookup
import app.brokoli5191.selkie.download.OFFLINE
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.download.VideoClip
import app.brokoli5191.selkie.download.WIFI
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.download.failure
import app.brokoli5191.selkie.download.toSelector
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.gallery.postJson
import app.brokoli5191.selkie.history.FakeHistoryDao
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.storage.FreeSpace
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
    private val photo = "https://www.tiktok.com/@mira/photo/7240000000000000630"
    private val tweet = "https://x.com/mira/status/20"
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

    /** What gallery-dl finds in every post, by the endings of the files. */
    private var postFiles = emptyList<String>()
    private var galleryDlError: String? = null
    private var isSearchSlow = false
    private val galleryDl = FakeGalleryDl {
        if (isSearchSlow) awaitCancellation()
        galleryDlError?.let(::print)
        answer(if (postFiles.isEmpty()) "[]" else postJson(*postFiles.toTypedArray()))
        end()
    }
    private var freeSpace = FreeSpace.Unknown
    private lateinit var queue: TestQueue
    private lateinit var history: History
    private lateinit var viewModel: SheetViewModel

    @After fun tearDown() = Dispatchers.resetMain()

    private fun runSheetTest(
        vararg templates: CommandTemplate,
        test: suspend TestScope.() -> Unit,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        queue = TestQueue(this)
        history =
            History(
                FakeHistoryDao(),
                SavedFiles(ApplicationProvider.getApplicationContext()),
                dispatcher,
                now = { testScheduler.currentTime + 1 },
            )
        viewModel = newViewModel(dispatcher, FakeCommandDao(*templates))
        runCurrent()
        test()
    }

    private fun newViewModel(dispatcher: CoroutineDispatcher, commands: CommandDao) =
        SheetViewModel(
            lookup =
                LinkLookup(
                    media =
                        MediaLookup(
                            ytDlp = ytDlp,
                            arguments = YtDlpArguments("certificates") { false },
                            connections = FakeConnections(),
                            retries = LookupRetries({ queue.networks.value.isConnected }),
                            folder = folder.root,
                            dispatcher = dispatcher,
                        ),
                    posts =
                        PostLookup(
                            galleryDl,
                            GalleryDlArguments("ffmpeg", folder.root),
                            FakeConnections(),
                            dispatcher,
                        ),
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
            history = history,
            repairOf = queue::repairOf,
            networks = queue.networks,
            measureSpace = { freeSpace },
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

    private fun foundPlaylist(vararg names: String = arrayOf("a", "b")): ProcessOutput {
        val entries =
            names.withIndex().joinToString { (index, name) ->
                """{"_type": "url", "id": "${index + 1}", "title": "${name.uppercase()}",
                    "url": "https://example.com/$name"}"""
            }
        return ProcessOutput(
            0,
            """{"_type": "playlist", "title": "Mix", "original_url": "$link",
                "entries": [$entries]}""",
        )
    }

    /**
     * The entries are complete, they do not lead to pages of their own.
     *
     * @param between what yt-dlp says about something between the two videos
     */
    private fun foundPost(between: String = "") =
        ProcessOutput(
            0,
            """{"_type": "playlist", "title": "Two otters", "original_url": "$link", "entries": [
                {"id": "1", "title": "A", "url": "https://example.com/a.mp4"}, $between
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
    fun `one song does not turn the next videos into songs`() = runSheetTest {
        open(link)
        answer(foundVideo(formats = SOUND))
        viewModel.take(listOf(otherLink))
        assertEquals(DownloadKind.Video, state.kind)

        open(link)
        answer(foundVideo(formats = SOUND))
        viewModel.download()

        assertEquals(DownloadKind.Video, settings[Memory.LastType])
        open(otherLink)
        assertEquals(DownloadKind.Video, state.kind)
    }

    @Test
    fun `asking again after an error can help`() = runSheetTest {
        open(link)
        answer(failed("[example] 1: This video is DRM protected"))
        assertEquals(ErrorCategory.Drm, (state.answer as Answer.Failed).error.category)

        answers[link] = CompletableDeferred(foundVideo("Otters"))
        viewModel.fix(Remedy.Retry)
        runCurrent()

        assertEquals("Otters", title)
    }

    @Test
    fun `asking again after Python did not start is a real second try`() = runSheetTest {
        open(link)
        answer(failed("[example] 1: This video is DRM protected"))
        answers[link] = CompletableDeferred(NO_PYTHON)
        viewModel.fix(Remedy.Retry)
        runCurrent()
        assertEquals(ErrorCategory.PythonDoesNotStart, error.error.category)
        assertFalse("The first error was another one", queue.repair.mayUnpack)

        viewModel.fix(Remedy.Retry)

        assertTrue(queue.repair.mayUnpack)
    }

    @Test
    fun `the same goes for the playlist around a video that is known`() = runSheetTest {
        open(link)
        answer(foundVideo("Otters"))
        answers[link] = CompletableDeferred(NO_PYTHON)
        viewModel.showPlaylist()
        runCurrent()

        viewModel.fix(Remedy.Retry)

        assertTrue(queue.repair.mayUnpack)
    }

    @Test
    fun `what slides out leads nowhere any more`() = runSheetTest {
        open(link)
        viewModel.showFormats()
        viewModel.download()
        val done = state

        viewModel.back()
        viewModel.showSignIn()
        viewModel.fix(Remedy.Retry)
        viewModel.allow(Consent.MobileData)
        viewModel.saveForLater()
        assertEquals(done, state)
        assertTrue(settings[Memory.SavedLinks].isEmpty())

        viewModel.close()
        viewModel.back()
        viewModel.showSignIn()
        viewModel.fix(Remedy.Retry)
        viewModel.allow(Consent.MobileData)
        viewModel.download()
        assertEquals(SheetState(), state)
        assertEquals(1, tasks.size)
    }

    @Test
    fun `knows beforehand what the downloads are going to wait for`() = runSheetTest {
        open(link)
        assertNull(viewModel.obstacle.first())

        queue.change(OFFLINE)
        assertEquals(TaskState.Reason.Offline, viewModel.obstacle.first())
        queue.change(MOBILE_DATA)
        assertEquals(TaskState.Reason.MobileData, viewModel.obstacle.first())

        // Whoever allows a hotspot has not allowed mobile data.
        queue.change(HOTSPOT)
        assertEquals(TaskState.Reason.MeteredWifi, viewModel.obstacle.first())
        viewModel.allow(Consent.MeteredWifi)
        assertNull(viewModel.obstacle.first())
        queue.change(MOBILE_DATA)
        assertEquals(TaskState.Reason.MobileData, viewModel.obstacle.first())

        settings[Connection.MobileData] = true
        assertNull(viewModel.obstacle.first())
    }

    /** Somebody comes to the sheet, or back to it. */
    private fun TestScope.look(phone: Long): Shortage? {
        freeSpace = FreeSpace(phone)
        viewModel.lookForSpace()
        runCurrent()
        return viewModel.shortageOf(state, viewModel.freeSpace.value)
    }

    @Test
    fun `says beforehand that there is not enough room`() = runSheetTest {
        open(link)
        assertNull("Nobody knows how large it is", look(phone = 0))

        answer(foundVideo(formats = LARGE_VIDEO))
        assertEquals(Shortage(needed = 6_000, free = 5_000), look(phone = 5_000))

        assertNull("Somebody has made room", look(phone = 6_000))
        assertEquals("That is no reason to ask the website again", 1, ytDlp.calls.size)
    }

    @Test
    fun `whoever wants it anyway gets it`() = runSheetTest {
        open(link)
        answer(foundVideo(formats = LARGE_VIDEO))
        look(phone = 0)

        viewModel.download()

        assertEquals(link, tasks.single().url)
    }

    @Test
    fun `says nothing about room if nobody knows how much it takes`() =
        runSheetTest(songs) {
            open(link)
            answer(foundVideo())
            assertNull("The website does not say it", look(phone = 0))

            answers[link] = CompletableDeferred(foundPlaylist())
            open(link)
            assertTrue(state.answer is Answer.Playlist)
            assertNull(look(phone = 0))

            open(otherLink)
            answer(foundVideo(formats = LARGE_VIDEO), otherLink)
            settings[Behavior.Commands] = true
            viewModel.choose(DownloadKind.Command)
            runCurrent()
            assertNull("A command does whatever it wants", look(phone = 0))
        }

    @Test
    fun `every format has its own size`() = runSheetTest {
        open(link)
        answer(foundVideo(formats = "$LARGE_VIDEO, $VIDEO"))
        look(phone = 5_000)
        val formats = (state.answer as Answer.Media).info.formats.orEmpty()

        fun shortageOf(format: Format) =
            viewModel.shortageOf(state, FormatChoice(listOf(format)), viewModel.freeSpace.value)
        assertEquals(Shortage(6_000, 5_000), shortageOf(formats.first()))
        assertNull(shortageOf(formats.first().copy(fileSize = 2_000.0)))
        assertNull(shortageOf(formats.last()))
    }

    @Test
    fun `without a connection a link goes on in the queue as soon as there is one`() =
        runSheetTest {
            queue.change(OFFLINE)
            // A shorter interruption stops nothing in the queue.
            advanceTimeBy(4.seconds)
            open(link)
            answer(failed("[example] 1: [Errno 7] No address associated with hostname"))
            assertNull(state.expectedFailure(viewModel.obstacle.first()))

            viewModel.download()
            runCurrent()
            val waiting = TaskState.WaitingForNetwork(TaskState.Reason.Offline)
            assertEquals(waiting, tasks.single().state)

            queue.change(WIFI)
            assertTrue(tasks.single().state.isRunning)
        }

    private val noConnection = "[example] 1: [Errno 7] No address associated with hostname"

    @Test
    fun `looks again by itself as soon as there is a connection`() = runSheetTest {
        queue.change(OFFLINE)
        open(link)
        answer(failed(noConnection))
        answers[link] = CompletableDeferred(foundVideo("Otters"))
        runCurrent()
        assertTrue(state.answer is Answer.Failed)

        // Nobody has allowed it for downloads, but a look costs next to nothing.
        queue.change(MOBILE_DATA)
        runCurrent()

        assertEquals("Otters", title)
    }

    @Test
    fun `looks again once each time when the connection is back`() = runSheetTest {
        queue.change(OFFLINE)
        open(link)
        answer(failed(noConnection))
        suspend fun reconnect(): Int {
            val before = ytDlp.calls.size
            queue.change(OFFLINE)
            queue.change(WIFI)
            // Asking may take a few tries of its own.
            advanceTimeBy(1.minutes)
            return ytDlp.calls.size - before
        }

        val tries = reconnect()
        assertTrue("$tries", tries > 0)
        assertTrue(state.answer is Answer.Failed)
        val calls = ytDlp.calls.size
        advanceTimeBy(1.minutes)
        assertEquals(calls, ytDlp.calls.size)

        assertEquals(tries, reconnect())
    }

    @Test
    fun `does not ask again if the website was to blame`() = runSheetTest {
        queue.change(OFFLINE)
        open(link)
        answer(failed("[example] 1: This video is DRM protected"))
        val calls = ytDlp.calls.size

        queue.change(WIFI)
        runCurrent()

        assertEquals(calls, ytDlp.calls.size)
    }

    @Test
    fun `asks again only when nobody is busy with something else`() =
        runSheetTest(songs) {
            queue.change(OFFLINE)
            open(link)
            answer(failed(noConnection))
            answers[link] = CompletableDeferred(foundVideo("Otters"))
            val calls = ytDlp.calls.size

            viewModel.editLinks()
            queue.change(WIFI)
            runCurrent()
            assertEquals(calls, ytDlp.calls.size)

            viewModel.choose(DownloadKind.Command)
            viewModel.take(listOf(link))
            runCurrent()
            assertEquals(calls, ytDlp.calls.size)

            viewModel.choose(DownloadKind.Video)
            runCurrent()
            assertEquals("Otters", title)
        }

    @Test
    fun `asks nobody any more when the sheet is gone`() = runSheetTest {
        queue.change(OFFLINE)
        open(link)
        answer(failed(noConnection))
        val calls = ytDlp.calls.size

        viewModel.download()
        queue.change(WIFI)
        runCurrent()

        // The queue is what asks from here on.
        assertEquals(calls, ytDlp.calls.size)
        assertTrue(state.answer is Answer.Failed)
    }

    @Test
    fun `mobile data is allowed for everything that begins here and for nothing else`() =
        runSheetTest {
            queue.change(MOBILE_DATA)
            open(link)
            viewModel.allow(Consent.MobileData)
            // Somebody has forgotten one of the links.
            viewModel.editLinks()
            viewModel.take(listOf(link, otherLink))
            assertNull(viewModel.obstacle.first())

            viewModel.download()
            runCurrent()

            assertEquals(listOf(true, true), tasks.map { it.state.isRunning })
            assertFalse(settings[Connection.MobileData])

            open(photo)
            assertEquals(TaskState.Reason.MobileData, viewModel.obstacle.first())
            viewModel.download()
            runCurrent()
            assertEquals(
                TaskState.WaitingForNetwork(TaskState.Reason.MobileData),
                tasks.last().state,
            )
        }

    @Test
    fun `the links are still there after Android has ended the app`() = runSheetTest {
        assertNull(viewModel.save())
        fun end(): Bundle? {
            val saved = viewModel.save()
            viewModel.close()
            return saved
        }

        open()
        viewModel.restore(end()!!)
        assertEquals(Step.Links, state.step)

        viewModel.take(listOf(link, otherLink))
        viewModel.restore(end()!!)
        assertEquals(Step.Options, state.step)
        assertEquals(listOf(link, otherLink), state.links)

        viewModel.editLinks()
        viewModel.restore(end()!!)
        assertEquals(Step.Links, state.step)
        assertEquals(listOf(link, otherLink), state.links)

        viewModel.take(listOf(link))
        viewModel.showFormats()
        viewModel.restore(end()!!)
        assertEquals(Step.Options, state.step)

        viewModel.download()
        assertNull(end())
    }

    // The text of the field on the first page is saved under this number.
    @Test
    fun `the sheet keeps its number after Android has ended the app`() = runSheetTest {
        open()
        viewModel.close()
        open()
        val opening = state.opening
        val saved = viewModel.save()!!

        viewModel = newViewModel(StandardTestDispatcher(testScheduler), FakeCommandDao())
        viewModel.restore(saved)

        assertEquals(opening, state.opening)
    }

    @Test
    fun `turning the phone changes nothing`() = runSheetTest {
        open(link)
        answer(foundVideo("Otters"))
        val before = state

        viewModel.restore(viewModel.save()!!)

        assertEquals(before, state)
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
    fun `a command leaves no trace either if somebody wants that`() =
        runSheetTest(songs) {
            settings[Behavior.Commands] = true
            settings[Behavior.Incognito] = true
            open(link)

            viewModel.choose(DownloadKind.Command)
            viewModel.download()

            assertEquals(Task.Job.Command(songs, incognito = true), tasks.single().job)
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
        assertFalse(state.hasDownloads)
        assertTrue(tasks.isEmpty())

        open(link, otherLink)
        viewModel.saveForLater()
        assertEquals(listOf(link, otherLink), settings[Memory.SavedLinks])

        open(link)
        viewModel.download()
        assertTrue(state.hasDownloads)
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
    fun `the chosen videos stay chosen for another type`() = runSheetTest {
        open(link)
        answer(foundPlaylist())
        viewModel.showPlaylist()
        viewModel.choose { setOf(2) }
        viewModel.back()

        viewModel.choose(DownloadKind.Audio)
        viewModel.showPlaylist()
        assertEquals(setOf(2), (state.playlist as Answer.Playlist).chosen)

        viewModel.take(listOf(otherLink))
        answer(foundPlaylist(), otherLink)
        assertNull((state.playlist as Answer.Playlist).chosen)
    }

    @Test
    fun `the same goes for the playlist around a video`() = runSheetTest {
        open(link)
        answer(foundVideo("Otters"))
        answers[link] = CompletableDeferred(foundPlaylist())
        viewModel.showPlaylist()
        runCurrent()

        viewModel.choose { setOf(1) }
        viewModel.back()
        viewModel.showPlaylist()

        assertEquals(setOf(1), (state.playlist as Answer.Playlist).chosen)
        assertEquals("Otters", title)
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
    fun `of a post, the sheet downloads what was chosen on the page`() = runSheetTest {
        open(link)
        answer(foundPost())
        viewModel.showPlaylist()

        viewModel.choose { setOf(1, 2) }
        assertNull("Everything is one download", state.chosenVideos)
        viewModel.choose { emptySet() }
        assertNull("Nobody wants nothing", state.chosenVideos)
        viewModel.choose { setOf(2) }
        viewModel.back()
        viewModel.choose(DownloadKind.Audio)
        viewModel.download()

        assertEquals("B", tasks.single().info.title)
        assertEquals(2, (tasks.single().job as Task.Job.Media).item?.index)
    }

    @Test
    fun `all videos of a post are one download from their own page too`() = runSheetTest {
        openPost("jpg", url = tweet)
        isSearchSlow = true
        answer(foundPost(), tweet)
        viewModel.showPlaylist()

        viewModel.download(positions = listOf(1, 2))

        assertEquals(tweet, tasks.single().ownUrl)
        assertEquals(2, tasks.single().info.count)
        assertNull("It goes on looking for images", imagesOfTask)
    }

    // yt-dlp has nothing to say about them, but they have their place among the videos.
    @Test
    fun `the images of a post are no videos to choose from`() = runSheetTest {
        open(link)
        answer(foundPost(between = "null,"))

        viewModel.choose { setOf(1, 3) }
        assertNull("These are all videos", state.chosenVideos)
        viewModel.choose { setOf(3) }
        assertEquals(listOf(3), state.chosenVideos)

        save("A.mp4", "B.mp4")
        assertEquals("Both of them are there", "A.mp4", hint)
    }

    // The first question had to be repeated, for example.
    @Test
    fun `the choice survives when the sheet gets its answer after the page`() = runSheetTest {
        open(link)
        val slow = answers.remove(link)!!
        viewModel.showPlaylist()
        answer(foundPlaylist())
        viewModel.choose { setOf(2) }

        slow.complete(foundPlaylist())
        runCurrent()

        assertTrue(state.answer is Answer.Playlist)
        assertEquals(setOf(2), (state.playlist as Answer.Playlist).chosen)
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
        assertEquals(listOf(sound).toSelector(), preferences.formatId)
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

    /** The website has changed. What yt-dlp says next comes with another version. */
    private fun TestScope.failWithOldYtDlp(next: ProcessOutput? = null, url: String = link) {
        val answer = answerTo(url)
        if (next == null) answers.remove(url) else answers[url] = CompletableDeferred(next)
        answer.complete(OUTDATED)
        runCurrent()
    }

    private fun TestScope.finishUpdate(version: String?) {
        queue.repair.finish(version)
        runCurrent()
    }

    private val error: Answer.Failed
        get() = state.answer as Answer.Failed

    private val updating: Answer.Updating?
        get() = state.answer as? Answer.Updating

    @Test
    fun `asks again with a newer yt-dlp`() = runSheetTest {
        queue.repair.isAllowed = true
        open(link)

        failWithOldYtDlp(next = foundVideo("Otters"))
        assertEquals(false, updating?.isWaiting)
        finishUpdate("2")

        assertEquals("Otters", title)
        assertEquals(2, ytDlp.calls.size)
    }

    // YouTube asks for a login as well if it does not know the app any more that yt-dlp claims to
    // be.
    @Test
    fun `a newer yt-dlp comes before a login that may not be needed`() = runSheetTest {
        queue.repair.isAllowed = true
        open(link)
        val request = answerTo(link)
        answers[link] = CompletableDeferred(foundVideo("Otters"))
        request.complete(
            ProcessOutput(
                1,
                stderr =
                    "WARNING: [youtube] YouTube said: ERROR - Precondition check failed.\n" +
                        "ERROR: [youtube] 1: Please sign in. Use --cookies-from-browser or " +
                        "--cookies for the authentication.",
            ),
        )
        runCurrent()

        assertEquals(ErrorCategory.LoginRequired, updating?.error?.category)
        finishUpdate("2")

        assertEquals("Otters", title)
    }

    @Test
    fun `gives up if the new yt-dlp does not understand the website either`() = runSheetTest {
        queue.repair.isAllowed = true
        open(link)

        failWithOldYtDlp(next = OUTDATED)
        finishUpdate("2")

        assertEquals(ErrorCategory.ExtractorBroken, error.error.category)
        assertTrue(error.isNewest)
        assertEquals(2, ytDlp.calls.size)
        assertEquals(1, queue.repair.updates)
    }

    @Test
    fun `does not ask again if there is no newer yt-dlp`() = runSheetTest {
        queue.repair.isAllowed = true
        open(link)

        failWithOldYtDlp(next = foundVideo())
        finishUpdate("1")

        assertTrue(error.isNewest)
        assertEquals(OUTDATED.stderr.trim(), error.details)
        assertEquals(1, ytDlp.calls.size)
    }

    @Test
    fun `the details have everything that yt-dlp has said`() = runSheetTest {
        val log = "WARNING: [odd] Some formats may be missing\nERROR: [odd] 1: Unable to extract x"
        open(link)

        answer(ProcessOutput(1, stderr = log))

        assertEquals("ERROR: [odd] 1: Unable to extract x", error.error.message)
        assertEquals(log, error.details)
    }

    @Test
    fun `a yt-dlp that was only unpacked is no newer one`() = runSheetTest {
        queue.repair.isAllowed = true
        queue.repair.unpacks = "2"
        open(link)

        failWithOldYtDlp(next = foundVideo("Otters"))
        assertEquals(false, updating?.isWaiting)
        finishUpdate("3")

        assertEquals("Otters", title)
        assertEquals(1, queue.repair.updates)
    }

    @Test
    fun `updates only on demand if the settings forbid the rest`() = runSheetTest {
        open(link)
        failWithOldYtDlp(next = foundVideo("Otters"))
        assertFalse(error.isNewest)
        assertEquals(0, queue.repair.updates)

        viewModel.fix(Remedy.UpdateAndRetry)
        runCurrent()
        assertEquals(false, updating?.isWaiting)
        finishUpdate("2")

        assertEquals("Otters", title)
    }

    @Test
    fun `asks again even if the update that was asked for fails`() = runSheetTest {
        open(link)
        failWithOldYtDlp(next = OUTDATED)

        viewModel.fix(Remedy.UpdateAndRetry)
        runCurrent()
        finishUpdate(null)

        assertEquals(2, ytDlp.calls.size)
        assertFalse(error.isNewest)
    }

    @Test
    fun `says that an update has to wait for running downloads`() = runSheetTest {
        queue.repair.isAllowed = true
        queue.enqueue(1)
        open(link)

        failWithOldYtDlp()

        assertEquals(true, updating?.isWaiting)
    }

    @Test
    fun `a sheet that was closed during an update stays closed`() = runSheetTest {
        queue.repair.isAllowed = true
        open(link)
        failWithOldYtDlp(next = foundVideo())

        viewModel.close()
        finishUpdate("2")

        assertEquals(SheetState(), state)
        assertEquals(1, ytDlp.calls.size)
    }

    private val images: Answer.Images
        get() = state.answer as Answer.Images

    private fun TestScope.openPost(vararg files: String, url: String = photo) {
        postFiles = files.asList()
        open(url)
    }

    @Test
    fun `shows everything that is in a post with images`() = runSheetTest {
        openPost("jpg", "mp4", "mp3")

        assertEquals(Step.Options, state.step)
        assertEquals(3, images.post.parts.size)
        assertEquals(images.post.parts, images.chosenParts)
        assertTrue(ytDlp.calls.isEmpty())
    }

    @Test
    fun `whoever wants audio gets the music of a post at first`() = runSheetTest {
        settings[Memory.LastType] = DownloadKind.Audio

        openPost("jpg", "mp3")
        assertEquals(listOf(MediaType.Audio), images.chosenParts.map { it.type })

        openPost("jpg", "jpg")
        assertEquals(2, images.chosen.size)
    }

    @Test
    fun `the type can change while the website thinks about a post`() = runSheetTest {
        postFiles = listOf("jpg", "mp3")
        open(tweet)
        viewModel.choose(DownloadKind.Audio)

        answer(failed("[twitter] 20: No video could be found in this tweet"), tweet)

        assertEquals(listOf(MediaType.Audio), images.chosenParts.map { it.type })
    }

    @Test
    fun `downloads the parts of a post that somebody has chosen`() = runSheetTest {
        openPost("jpg", "png", "mp3")
        val (first, second, music) = images.post.parts

        viewModel.toggle(music)
        viewModel.toggle(first)
        viewModel.toggle(first)
        viewModel.toggle(second)
        viewModel.download()

        val task = tasks.single()
        val part = (task.job as Task.Job.Post).parts.single()
        assertEquals(photo, task.url)
        assertEquals("Garden", task.info.title)
        assertEquals(setOf(MediaType.Image), task.types)
        assertEquals(first.number, part.number)
        // The queue is written to a file, and nobody looks at the previews any more.
        assertTrue(first.previewUrl.isNotEmpty())
        assertEquals("", part.previewUrl)
    }

    @Test
    fun `there is nothing to download as long as nothing is chosen`() = runSheetTest {
        openPost("jpg", "jpg")

        viewModel.toggleAll()
        viewModel.download()
        assertTrue(tasks.isEmpty())
        assertFalse(state.isDone)

        viewModel.toggle(images.post.parts.first())
        viewModel.toggleAll()
        assertEquals(2, images.chosen.size)
    }

    @Test
    fun `mentions the images next to the video of a post`() = runSheetTest {
        openPost("mp4", "jpg", "jpg", url = tweet)
        answer(foundVideo("Otters"), tweet)
        assertEquals("Otters", title)
        assertEquals(2, state.withImages?.count(MediaType.Image))

        viewModel.showImages()

        assertEquals(3, images.chosen.size)
        assertNull(state.withImages)

        viewModel.download()
        assertEquals(3, (tasks.single().job as Task.Job.Post).parts.size)
    }

    private val chosenParts: List<String>
        get() = images.chosenParts.map { "${it.type} ${it.position}" }

    // It stands in a post that this one quotes, for example.
    @Test
    fun `a video that only yt-dlp knows stands next to the images`() = runSheetTest {
        openPost("jpg", "jpg", url = tweet)
        viewModel.choose(DownloadKind.Audio)
        answer(foundVideo("Otters"), tweet)

        viewModel.showImages()
        assertEquals(listOf("Video 1", "Image 1", "Image 2"), chosenParts)
        viewModel.toggle(images.post.parts.last())
        viewModel.download()

        val task = tasks.single()
        assertEquals(tweet, task.url)
        assertEquals("Otters", task.info.title)
        assertEquals(MediaType.Video, task.preferences?.type)
        assertEquals(listOf(MediaType.Video, MediaType.Image), task.info.parts)
        assertEquals(listOf(1), imagesOfTask?.map { it.position })
    }

    @Test
    fun `without the video, the images are downloaded alone`() = runSheetTest {
        openPost("jpg", "jpg", url = tweet)
        answer(foundVideo("Otters"), tweet)

        viewModel.showImages()
        viewModel.toggle(images.post.parts.first())
        viewModel.download()

        val parts = (tasks.single().job as Task.Job.Post).parts
        assertEquals(listOf(MediaType.Image, MediaType.Image), parts.map { it.type })
    }

    @Test
    fun `without the images, the video is downloaded alone`() = runSheetTest {
        openPost("jpg", url = tweet)
        answer(foundVideo("Otters"), tweet)

        viewModel.showImages()
        viewModel.toggle(images.post.parts.last())
        viewModel.download()

        assertEquals(emptyList<PostPart>(), imagesOfTask)
    }

    @Test
    fun `the videos chosen before stay chosen next to the images`() = runSheetTest {
        openPost("jpg", url = tweet)
        answer(foundPost(), tweet)
        viewModel.showPlaylist()
        viewModel.choose { setOf(2) }
        viewModel.back()

        viewModel.showImages()
        assertEquals(listOf("Video 2", "Image 1"), chosenParts)
        viewModel.download()

        val (video, post) = tasks
        assertEquals(2, (video.job as Task.Job.Media).item?.index)
        assertEquals(1, (post.job as Task.Job.Post).parts.size)
    }

    // A post on X links to a playlist, for example.
    @Test
    fun `the same goes for videos that a post only links to`() = runSheetTest {
        openPost("jpg", url = tweet)
        answer(foundPlaylist(), tweet)
        viewModel.showPlaylist()
        viewModel.choose { setOf(2) }

        viewModel.showImages()

        assertEquals("Everything is on the sheet now", Step.Options, state.step)
        assertEquals("What is in the post comes first", listOf("Image 1", "Video 2"), chosenParts)
        viewModel.download()
        assertEquals(listOf("https://example.com/b", tweet), tasks.map { it.ownUrl })
    }

    @Test
    fun `nobody gets a whole channel by asking for the images`() = runSheetTest {
        openPost("jpg", url = tweet)
        answer(foundPlaylist(*Array(51) { "$it" }), tweet)

        viewModel.showImages()

        assertEquals(listOf("Image 1"), chosenParts)
        assertEquals("All videos are there to choose from", 52, images.post.parts.size)
    }

    @Test
    fun `whoever chooses again after an error hears of the images as well`() = runSheetTest {
        val failed = Task(tweet, Task.Job.Media(DownloadPreferences()), id = "1")
        queue.downloader.enqueue(failed)
        runCurrent()
        queue.finish(1, failure(ErrorCategory.Playlist))
        postFiles = listOf("jpg")

        viewModel.chooseAgain(queue.taskOf(1)!!)
        answer(foundPlaylist(), tweet)
        assertEquals(Step.Playlist, state.step)
        assertEquals(1, state.withImages?.count(MediaType.Image))
        viewModel.showImages()
        viewModel.download()

        assertEquals("The failed one is gone", 3, tasks.size)
        assertFalse(failed.id in tasks.map { it.id })
    }

    @Test
    fun `all videos of a post and its images are one download`() = runSheetTest {
        openPost("jpg", url = tweet)
        answer(foundPost(), tweet)

        viewModel.showImages()
        viewModel.download()

        assertEquals(tweet, tasks.single().ownUrl)
        assertEquals(2, tasks.single().info.count)
        assertEquals(1, imagesOfTask?.size)
    }

    @Test
    fun `the videos chosen before stay chosen if gallery-dl knows them as well`() = runSheetTest {
        openPost("mp4", "mp4", "jpg", url = tweet)
        answer(foundPost(), tweet)
        viewModel.choose { setOf(2) }

        viewModel.showImages()

        assertNull(images.fromYtDlp)
        assertEquals(listOf("Video 2", "Image 1"), chosenParts)
    }

    private val imagesOfTask: List<PostPart>?
        get() = (tasks.single().job as Task.Job.Media).images

    @Test
    fun `whoever does not wait for the images leaves the search to the task`() = runSheetTest {
        openPost("mp4", "jpg", url = tweet)
        isSearchSlow = true
        answer(foundVideo("Otters"), tweet)
        assertEquals("Otters", title)

        viewModel.download()

        assertNull("Nobody knows yet whether there are some", imagesOfTask)
    }

    @Test
    fun `images that were mentioned are only there for those who ask for them`() = runSheetTest {
        openPost("mp4", "jpg", url = tweet)
        answer(foundVideo("Otters"), tweet)

        viewModel.download()

        assertEquals(emptyList<PostPart>(), imagesOfTask)
    }

    @Test
    fun `a post without a video shows its images`() = runSheetTest {
        openPost("jpg", url = tweet)

        answer(failed("[twitter] 20: No video could be found in this tweet"), tweet)

        assertEquals(1, images.chosen.size)
        assertNull(state.withImages)
    }

    private fun TestScope.finishInstallation(isSuccess: Boolean) {
        if (isSuccess) galleryDl.version.value = "1.32.23"
        queue.galleryDlRepair.finish(galleryDl.version.value)
        runCurrent()
    }

    @Test
    fun `shows the images as soon as gallery-dl is installed`() = runSheetTest {
        galleryDl.version.value = null
        // Other downloads do not have to wait for it, nor the other way round.
        queue.enqueue(1)
        openPost("jpg", "jpg")
        assertEquals(ErrorCategory.ComponentMissing, error.error.category)
        assertEquals(0, queue.galleryDlRepair.updates)

        viewModel.fix(Remedy.InstallComponent)
        runCurrent()
        assertEquals(ErrorCategory.ComponentMissing, updating?.error?.category)
        assertEquals(false, updating?.isWaiting)
        finishInstallation(isSuccess = true)

        assertEquals(2, images.chosen.size)
        assertEquals(0, queue.repair.updates)
    }

    @Test
    fun `says why gallery-dl could not be installed`() = runSheetTest {
        galleryDl.version.value = null
        openPost("jpg")

        repeat(2) {
            viewModel.fix(Remedy.InstallComponent)
            runCurrent()
            finishInstallation(isSuccess = false)

            assertEquals(queue.galleryDlRepair.problem, error.error)
        }
        assertEquals(2, queue.galleryDlRepair.updates)
    }

    @Test
    fun `the music of a post stays while its images are missing`() = runSheetTest {
        galleryDl.version.value = null
        val post = "https://www.tiktok.com/@mira/video/7240000000000000630"
        open(post)
        answer(foundVideo("Song", SOUND), post)
        assertEquals("Song", title)
        assertEquals(ErrorCategory.ComponentMissing, state.answer.problem?.error?.category)

        viewModel.fix(Remedy.InstallComponent)
        runCurrent()
        finishInstallation(isSuccess = false)
        assertEquals("Song", title)
        assertEquals(queue.galleryDlRepair.problem, state.answer.problem?.error)

        postFiles = listOf("jpg", "mp3")
        viewModel.fix(Remedy.InstallComponent)
        runCurrent()
        finishInstallation(isSuccess = true)
        assertEquals(1, images.post.count(MediaType.Image))
    }

    @Test
    fun `an outdated gallery-dl is updated and not yt-dlp`() = runSheetTest {
        galleryDlError = "[tiktok][error] https://a.test: Failed to extract post (KeyError: 'item')"
        queue.galleryDlRepair.isAllowed = true
        openPost()
        assertEquals(ErrorCategory.ExtractorBroken, updating?.error?.category)

        galleryDlError = null
        postFiles = listOf("jpg", "jpg")
        queue.galleryDlRepair.finish("1.33.0")
        runCurrent()

        assertEquals(2, images.chosen.size)
        assertEquals(0, queue.repair.updates)
    }

    @Test
    fun `images have no formats to choose from`() = runSheetTest {
        postFiles = listOf("jpg", "jpg")
        val error = failure(ErrorCategory.FormatUnavailable).error
        val task =
            Task(photo, Task.Job.Media(DownloadPreferences()), TaskState.Failed(error), id = "1")
        queue.downloader.enqueue(task)

        viewModel.chooseAgain(task)
        assertEquals(Step.Formats, state.step)
        runCurrent()
        assertEquals(Step.Options, state.step)
        viewModel.download()

        assertEquals(2, (tasks.single().job as Task.Job.Post).parts.size)
    }

    @Test
    fun `asks again after a login`() = runSheetTest {
        open(link)
        answer(failed("[youtube] 1: Sign in to confirm your age"))
        answers[link] = CompletableDeferred(foundVideo("Otters"))

        viewModel.showSignIn()
        assertEquals(Step.SignIn, state.step)
        viewModel.signedIn()
        runCurrent()

        assertEquals(Step.Options, state.step)
        assertEquals("Otters", title)
    }

    @Test
    fun `asks again after somebody was in the settings of the proxy`() = runSheetTest {
        open(link)
        answer(failed("[youtube] 1: HTTP Error 407: Proxy Authentication Required"))
        answers[link] = CompletableDeferred(foundVideo("Otters"))

        viewModel.showNetwork()
        assertEquals(Step.Network, state.step)
        viewModel.back()
        runCurrent()

        assertEquals(Step.Options, state.step)
        assertEquals("Otters", title)
    }

    private fun TestScope.failedTask(category: ErrorCategory): Task {
        val task = Task(link, Task.Job.Media(DownloadPreferences()), id = "1")
        queue.downloader.enqueue(task)
        runCurrent()
        queue.finish(1, failure(category))
        return queue.taskOf(1)!!
    }

    @Test
    fun `another format takes the place of the one that is not there`() = runSheetTest {
        viewModel.chooseAgain(failedTask(ErrorCategory.FormatUnavailable))
        assertEquals(Step.Formats, state.step)
        answer(foundVideo("Otters"))

        viewModel.download(FormatChoice((state.answer as Answer.Media).info.formats.orEmpty()))
        runCurrent()

        assertEquals("Otters", tasks.single().info.title)
        assertFalse(tasks.single().id == "1")
    }

    // Nobody can get it a second time, and nobody has asked to delete it.
    @Test
    fun `another format does not throw away what there is of a live stream`() = runSheetTest {
        val failed = failedTask(ErrorCategory.FormatUnavailable)
        queue.downloader.remove("1")
        queue.downloader.enqueue(failed.copy(recording = Task.Recording.Running))
        viewModel.chooseAgain(failed)
        answer(foundVideo("Otters"))

        viewModel.download(FormatChoice((state.answer as Answer.Media).info.formats.orEmpty()))
        runCurrent()

        assertEquals(2, tasks.size)
        assertTrue("1" in tasks.map(Task::id))
    }

    @Test
    fun `whoever chooses again has allowed mobile data already`() = runSheetTest {
        for (isAllowed in listOf(true, false)) {
            val failed = failedTask(ErrorCategory.FormatUnavailable)
            viewModel.chooseAgain(
                failed.copy(allowMobileData = isAllowed, allowMeteredWifi = isAllowed),
            )
            answer(foundVideo("Otters"))

            viewModel.download(FormatChoice((state.answer as Answer.Media).info.formats.orEmpty()))
            runCurrent()

            assertEquals(isAllowed, tasks.single().allowMobileData)
            assertEquals(isAllowed, tasks.single().allowMeteredWifi)
            queue.downloader.remove(tasks.single().id)
            runCurrent()
        }
    }

    @Test
    fun `the failed task stays if nobody chooses another format`() = runSheetTest {
        viewModel.chooseAgain(failedTask(ErrorCategory.FormatUnavailable))

        viewModel.back()

        assertEquals(SheetState(), state)
        assertEquals("1", tasks.single().id)
    }

    @Test
    fun `chooses from the playlist that nobody has chosen from`() = runSheetTest {
        viewModel.chooseAgain(failedTask(ErrorCategory.Playlist))
        assertEquals(Step.Playlist, state.step)
        assertEquals(Answer.Loading, state.playlist)
        answer(foundPlaylist())

        viewModel.download(positions = listOf(1, 2))
        runCurrent()

        assertEquals(listOf("A", "B"), tasks.map { it.info.title })
    }

    @Test
    fun `an error on the way to the playlist can be seen`() = runSheetTest {
        viewModel.chooseAgain(failedTask(ErrorCategory.Playlist))

        answer(failed("[example] 1: Private video"))

        assertTrue(state.playlist is Answer.Failed)
    }

    @Test
    fun `a playlist has no formats to choose from`() = runSheetTest {
        viewModel.chooseAgain(failedTask(ErrorCategory.FormatUnavailable))
        answer(foundPlaylist())

        assertEquals(Step.Playlist, state.step)
    }

    @Test
    fun `a single video has no videos to choose from`() = runSheetTest {
        viewModel.chooseAgain(failedTask(ErrorCategory.Playlist))
        answer(foundVideo())

        assertEquals(Step.Options, state.step)
    }

    @Test
    fun `says so if there is no playlist around the video`() = runSheetTest {
        open(link)
        answer(foundVideo("Otters"))

        viewModel.showPlaylist()
        runCurrent()

        val failed = state.playlist as Answer.Failed
        assertEquals(ErrorCategory.Unavailable, failed.error.category)
        assertEquals(Step.Playlist, state.step)
        assertEquals("Otters", title)
    }

    /** Downloads something and leaves its files in the folder of the test. */
    private suspend fun TestScope.save(
        vararg names: String,
        shared: String = link,
        info: MediaInfo = MediaInfo(id = "1", webpageUrl = shared, duration = 5),
        missing: Int = 0,
    ): List<File> {
        val files = names.map { folder.root.resolve(it).apply { writeText("a") } }
        history.add(info, files.map(File::getPath), shared, taskId = "", missing = missing)
        runCurrent()
        return files
    }

    /** The name of the file that the hint would open, or null if there is no hint. */
    private val hint: String?
        get() = state.savedFile?.let { File(it).name }

    @Test
    fun `says that a video is there already before the website has answered`() = runSheetTest {
        save("Otters.mp4")

        open(link)
        assertEquals("Otters.mp4", hint)

        answer(foundVideo("Otters"))
        assertEquals("Otters.mp4", hint)
    }

    @Test
    fun `says nothing if the file was deleted`() = runSheetTest {
        save("Otters.mp4").single().delete()

        open(link)
        answer(foundVideo("Otters"))

        assertNull(hint)
        viewModel.download()
        assertFalse(isDownloadedAgain)
    }

    private val isDownloadedAgain: Boolean
        get() = (tasks.single().job as Task.Job.Media).preferences.again

    @Test
    fun `a video does not stand in the way of its music`() = runSheetTest {
        save("Otters.mp4")
        open(link)
        answer(foundVideo("Otters"))

        viewModel.choose(DownloadKind.Audio)
        assertNull(hint)
        viewModel.choose(DownloadKind.Video)
        assertEquals("Otters.mp4", hint)

        save("Otters.m4a")
        viewModel.choose(DownloadKind.Audio)
        assertEquals("Otters.m4a", hint)
    }

    @Test
    fun `the archive does not stand in the way of a second copy or of the music`() {
        for (kind in listOf(DownloadKind.Video, DownloadKind.Audio)) {
            runSheetTest {
                save("Otters.mp4")
                open(link)
                viewModel.choose(kind)

                viewModel.download()

                assertTrue("$kind", isDownloadedAgain)
            }
        }
    }

    @Test
    fun `only the links that are there already are downloaded again`() {
        for (kind in listOf(DownloadKind.Video, DownloadKind.Audio)) {
            runSheetTest {
                save("Otters.mp4")
                open(link, otherLink)
                viewModel.choose(kind)

                viewModel.download()

                val again = tasks.associate {
                    it.url to (it.job as Task.Job.Media).preferences.again
                }
                assertEquals("$kind", mapOf(link to true, otherLink to false), again)
            }
        }
    }

    @Test
    fun `another format is a second copy as well`() = runSheetTest {
        save("Otters.mp4")
        open(link)
        answer(foundVideo("Otters"))
        viewModel.showFormats()

        viewModel.download(FormatChoice((state.answer as Answer.Media).info.formats.orEmpty()))

        assertTrue(isDownloadedAgain)
    }

    @Test
    fun `finds the video behind another short link as soon as the website has answered`() =
        runSheetTest {
            save(
                "Otters.mp4",
                shared = "https://sho.rt/1",
                info =
                    MediaInfo(
                        id = "1",
                        extractor = "Example",
                        webpageUrl = "https://example.com/watch/1",
                    ),
            )
            val other = "https://sho.rt/2"
            open(other)
            assertNull(hint)

            answer(
                ProcessOutput(
                    0,
                    """{"_type": "video", "id": "1", "title": "Otters", "ext": "mp4",
                        "extractor_key": "Example", "webpage_url": "https://example.com/otters"}""",
                ),
                other,
            )

            assertEquals("Otters.mp4", hint)
        }

    /** Opens a post with an image that shows the same video as another one, which is [saved]. */
    private suspend fun TestScope.openPostWithVideoOf(vararg saved: String) {
        val original = "https://x.com/otter/status/10"
        save(
            *saved,
            shared = original,
            info = MediaInfo(id = "1", extractor = "Twitter", webpageUrl = original),
        )
        openPost("jpg", url = tweet)
        answer(
            ProcessOutput(
                0,
                """{"_type": "video", "id": "1", "title": "Otters", "ext": "mp4",
                    "extractor_key": "Twitter", "webpage_url": "$tweet"}""",
            ),
            tweet,
        )
    }

    // Another post has shown the same video. The archive would keep all of this one from them.
    @Test
    fun `a video that is there already is still there next to the images`() = runSheetTest {
        openPostWithVideoOf("Otters.mp4")
        assertEquals("Otters.mp4", hint)

        viewModel.showImages()
        assertNull("The image is new", hint)
        viewModel.toggle(images.post.parts.last())
        assertEquals("Otters.mp4", hint)
        viewModel.toggle(images.post.parts.last())
        viewModel.download()

        assertTrue(isDownloadedAgain)
    }

    @Test
    fun `the images of another post with the same video are not the ones of this post`() =
        runSheetTest {
            openPostWithVideoOf("Otters.mp4", "Otters 1.jpg")

            viewModel.showImages()
            assertNull(hint)
            viewModel.download()

            assertTrue("The archive knows the video", isDownloadedAgain)
        }

    @Test
    fun `without a preview the link has to do`() = runSheetTest {
        settings[Behavior.Preview] = false
        save("Otters.mp4", shared = "$link?utm_source=share")

        open(link)
        assertEquals(Answer.None, state.answer)
        assertEquals("Otters.mp4", hint)

        open(otherLink)
        assertNull(hint)
    }

    @Test
    fun `follows the history while the sheet is open`() = runSheetTest {
        open(link)
        assertNull(hint)

        save("Otters.mp4")

        assertEquals("Otters.mp4", hint)
    }

    @Test
    fun `everybody gets another part of a live stream`() = runSheetTest {
        save("Otters.mp4")
        open(link)

        answer(
            ProcessOutput(
                0,
                """{"_type": "video", "id": "1", "title": "Otters", "ext": "mp4",
                    "is_live": true, "webpage_url": "$link"}""",
            ),
        )

        assertNull(hint)
    }

    @Test
    fun `marks those of several links that are there`() = runSheetTest {
        save("Otters.mp4")
        open(link, otherLink)
        assertEquals(listOf(true, false), state.links.map(state::isSaved))
        assertNull(hint)

        viewModel.choose(DownloadKind.Audio)
        assertEquals(listOf(false, false), state.links.map(state::isSaved))

        viewModel.choose(DownloadKind.Video)
        viewModel.download()
        assertEquals("Nothing is left out", 2, tasks.size)
    }

    @Test
    fun `marks the videos of a playlist that are there`() = runSheetTest {
        save("B.mp4", shared = "https://example.com/b")
        open(link)
        answer(foundPlaylist())

        val playlist = (state.answer as Answer.Playlist).playlist
        assertEquals(setOf(2), state.savedVideosOf(playlist))
        assertNull(hint)
        viewModel.choose(DownloadKind.Audio)
        assertEquals(emptySet<Int>(), state.savedVideosOf(playlist))
    }

    @Test
    fun `a post with two videos is only there if both of them are`() = runSheetTest {
        save("A.mp4")
        open(link)
        answer(foundPost())
        val post = (state.answer as Answer.Playlist).playlist
        assertNull(hint)
        assertEquals(emptySet<Int>(), state.savedVideosOf(post))

        save("A (1).mp4", "B.mp4")
        assertEquals("A (1).mp4", hint)
        assertEquals(setOf(1, 2), state.savedVideosOf(post))
    }

    @Test
    fun `the chosen parts of a post count by their types`() = runSheetTest {
        save("1.jpg", "2.jpg", shared = photo)
        openPost("jpg", "jpg", "mp4")
        assertNull(hint)

        viewModel.toggle(images.post.parts.last())
        assertEquals("1.jpg", hint)

        // Nobody knows whether this one of the two is there, but both of them are.
        viewModel.toggle(images.post.parts.first())
        assertEquals("1.jpg", hint)
    }

    @Test
    fun `a post that was not downloaded completely is not there`() = runSheetTest {
        save("1.jpg", shared = photo, missing = 1)
        openPost("jpg", "jpg")
        assertNull(hint)
    }

    @Test
    fun `asks first if something is there although it should download at once`() = runSheetTest {
        save("Otters.mp4")

        assertFalse(viewModel.downloadAtOnce(listOf(link, otherLink)))
        runCurrent()

        assertTrue(tasks.isEmpty())
        assertEquals(Step.Options, state.step)
        assertEquals(listOf(link, otherLink), state.links)
        assertTrue(state.isSaved(link))
    }

    @Test
    fun `says that the same is on its way already`() = runSheetTest {
        open(link)
        viewModel.download()
        assertFalse("Nobody has to hear that about what begins here", state.isUnderWay)

        open("$link?utm_source=share")
        assertTrue(state.isUnderWay)
        viewModel.choose(DownloadKind.Audio)
        assertFalse(state.isUnderWay)

        viewModel.take(listOf(otherLink, link))
        assertFalse(state.isUnderWay)
        viewModel.choose(DownloadKind.Video)
        assertEquals(listOf(false, true), state.links.map(state::isUnderWay))
    }

    @Test
    fun `asks first if the same is on its way although it should download at once`() =
        runSheetTest {
            assertTrue(viewModel.downloadAtOnce(listOf(link)))
            runCurrent()

            assertFalse(viewModel.downloadAtOnce(listOf(link)))
            runCurrent()
            assertEquals(1, tasks.size)
            assertEquals(Step.Options, state.step)

            queue.downloader.cancelAll()
            runCurrent()
            assertTrue("Now it is not any more", viewModel.downloadAtOnce(listOf(link)))
        }

    @Test
    fun `a part of a video, a live stream and a command are something else`() {
        val whole = Task(link, Task.Job.Media(DownloadPreferences()))
        val part = DownloadPreferences(clips = listOf(VideoClip(1, 2)))
        val others =
            listOf(
                whole.copy(job = Task.Job.Media(part)),
                whole.copy(info = MediaInfo(isLive = true)),
                whole.copy(job = Task.Job.Command(songs)),
                whole.copy(state = TaskState.Canceled()),
                whole.copy(url = otherLink),
            )

        assertEquals(
            mapOf(link to emptySet<MediaType>()),
            typesUnderWay(listOf(link), others),
        )
        assertEquals(
            mapOf(link to setOf(MediaType.Video)),
            typesUnderWay(listOf(link), others + whole),
        )
    }

    @Test
    fun `downloads at once if only the music is there`() = runSheetTest {
        save("Otters.m4a")

        assertTrue(viewModel.downloadAtOnce(listOf(link)))
        runCurrent()

        assertEquals(link, tasks.single().url)
    }

    private companion object {
        val OUTDATED =
            ProcessOutput(
                1,
                stderr =
                    "ERROR: [example] 1: Unable to extract title; please report this issue on " +
                        "https://github.com/yt-dlp/yt-dlp/issues?q= , filling out the appropriate " +
                        "issue template. Confirm you are on the latest version using yt-dlp -U\n",
            )
        val NO_PYTHON =
            ProcessOutput(
                1,
                stderr =
                    "CANNOT LINK EXECUTABLE \"/lib/libpython.so\": library \"libz.so\" not found\n",
            )
        const val VIDEO =
            """{"format_id": "18", "ext": "mp4", "vcodec": "avc1", "acodec": "mp4a", "width": 640,
                "height": 360}"""
        const val LARGE_VIDEO =
            """{"format_id": "22", "ext": "mp4", "vcodec": "avc1", "acodec": "mp4a",
                "filesize": 3000}"""
        const val SOUND =
            """{"format_id": "140", "ext": "m4a", "vcodec": "none", "acodec": "mp4a"}"""
    }
}
