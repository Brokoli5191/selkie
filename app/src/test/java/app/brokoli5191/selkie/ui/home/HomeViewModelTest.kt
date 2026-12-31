package app.brokoli5191.selkie.ui.home

import android.app.Application
import android.database.sqlite.SQLiteFullException
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.database.AppDatabase
import app.brokoli5191.selkie.database.HistoryDao
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.service.video
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.storage.libraryIn
import app.brokoli5191.selkie.ui.home.HomeFilter.StateFilter
import app.brokoli5191.selkie.ui.home.HomeSection.Kind
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
    private val savedFiles = SavedFiles(app)
    private var isFull = false
    private val entries =
        object : HistoryDao by database.history() {
            override suspend fun deleteAll(ids: List<Int>) {
                if (isFull) throw SQLiteFullException("database or disk is full")
                database.history().deleteAll(ids)
            }
        }
    private val history = History(entries, savedFiles)
    private val logs by lazy { TaskLogs(File(folder.root, "logs")) }
    private val library by lazy { libraryIn(folder.root) }
    private val screen = CoroutineScope(Dispatchers.Main)
    private var queue = TestQueue()
    private val model by lazy {
        HomeViewModel(
            appScope = queue.scope,
            downloader = queue.downloader,
            history = history,
            savedFiles = savedFiles,
            logs = logs,
            reports =
                Reports(
                    InstalledYtDlp(File(folder.root, "yt-dlp")),
                    InstalledGalleryDl(File(folder.root, "gallery-dl")),
                ),
            library = library,
        )
    }

    @After
    fun close() {
        screen.cancel()
        queue.close()
        database.close()
    }

    private fun startWith(vararg stored: Task) {
        queue.close()
        queue = TestQueue(stored.asList())
    }

    /** Opens the screen. Everything that is read from the database takes a moment. */
    private fun open() {
        screen.launch { model.state.collect {} }
        awaitState { true }
    }

    private fun awaitState(condition: (HomeState) -> Boolean): HomeState {
        repeat(1_000) {
            queue.settle()
            model.state.value?.takeIf(condition)?.let {
                return it
            }
            Thread.sleep(10)
        }
        throw AssertionError("Nothing happens after ${model.state.value}")
    }

    /** Adds something to the history whose file exists. */
    private fun download(name: String, taskId: String = name): File {
        val file = folder.newFile(name).apply { writeText("content") }
        runBlocking {
            history.add(MediaInfo(title = name), listOf(file.path), "https://example.com", taskId)
        }
        return file
    }

    private fun HomeState.kinds() = sections.map { it.kind::class }

    private fun HomeState.item(key: String) = items.getValue(key)

    @Test
    fun `says nothing before the history has been read`() {
        assertNull(model.state.value)
        open()

        assertEquals(HomeState(isEmpty = true), model.state.value)
    }

    // Otherwise the picture for an empty list would show up for a moment.
    @Test
    fun `says nothing before the queue has been read`() {
        startWith(video(state = TaskState.Canceled()))
        val states = mutableListOf<HomeState>()
        screen.launch { model.state.collect { it?.let(states::add) } }

        repeat(50) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertEquals(emptyList<HomeState>(), states)
        awaitState { states.isNotEmpty() }

        assertEquals(1, states.first().items.size)
    }

    @Test
    fun `shows the queue together with the history`() {
        download("a.mp4")
        open()
        queue.add(video("b"))

        val state = awaitState { it.kinds() == listOf(Kind.Running::class, Kind.Done::class) }

        assertEquals(2, state.items.size)
        assertFalse(state.isEmpty)
    }

    @Test
    fun `a filter hides everything else and goes away on the second tap`() {
        download("song.mp3")
        download("clip.mp4")
        open()
        awaitState { it.items.size == 2 }

        model.toggle(MediaType.Audio)
        val songs = awaitState { it.filter.type == MediaType.Audio }
        assertEquals(listOf("song.mp3"), songs.sections.flatMap { it.items }.map { it.key })
        // The details of a download stay open even if it is not in the list any more.
        assertEquals(setOf("song.mp3", "clip.mp4"), songs.items.keys)

        model.toggle(StateFilter.Stopped)
        val nothing = awaitState { it.filter.state == StateFilter.Stopped }
        assertEquals(emptyList<HomeSection>(), nothing.sections)
        assertFalse("There is something, but it is hidden", nothing.isEmpty)

        model.toggle(StateFilter.Stopped)
        model.toggle(MediaType.Audio)
        val everything = awaitState { it.filter == HomeFilter() }
        assertEquals(2, everything.sections.single().items.size)
    }

    // Otherwise nobody could get rid of a filter after deleting something.
    @Test
    fun `there are filters for many downloads and as long as one is chosen`() {
        repeat(7) { download("$it.mp4") }
        open()
        assertFalse(awaitState { it.items.size == 7 }.hasFilters)

        model.toggle(MediaType.Audio)
        assertTrue(awaitState { it.filter.type == MediaType.Audio }.hasFilters)
        model.toggle(MediaType.Audio)
        assertFalse(awaitState { it.filter == HomeFilter() }.hasFilters)

        download("7.mp4")
        assertTrue(awaitState { it.items.size == 8 }.hasFilters)
    }

    @Test
    fun `notices files that were deleted in the meantime`() {
        val file = download("a.mp4")
        download("b.mp4")
        open()
        assertEquals(emptySet<String>(), awaitState { it.items.size == 2 }.withoutFiles)

        file.delete()
        model.checkFiles()

        assertEquals(setOf("a.mp4"), awaitState { it.withoutFiles.isNotEmpty() }.withoutFiles)
    }

    /** The file that opens is the first one that is still there. */
    @Test
    fun `knows which files of a post are left`() {
        val files = listOf("1.jpg", "2.jpg").map { folder.newFile(it) }
        runBlocking {
            history.add(MediaInfo(title = "a"), files.map { it.path }, "https://a.b", "a")
        }
        open()
        val item = awaitState { it.items.size == 1 }.item("a")
        assertEquals(files.map { it.path }, runBlocking { model.filesOf(item) })

        files[0].delete()
        model.checkFiles()

        assertEquals(listOf(files[1].path), runBlocking { model.filesOf(item) })
        assertEquals(emptySet<String>(), model.state.value?.withoutFiles)
    }

    @Test
    fun `forgets a download and keeps its file`() {
        val file = download("a.mp4")
        download("b.mp4")
        open()

        model.remove(awaitState { it.items.size == 2 }.item("a.mp4"), withFiles = false)

        assertEquals(setOf("b.mp4"), awaitState { it.items.size == 1 }.items.keys)
        assertTrue(file.exists())
    }

    @Test
    fun `what was only taken off the list can come back`() {
        download("a.mp4")
        open()
        val item = awaitState { it.items.size == 1 }.item("a.mp4") as HomeItem.InHistory

        model.remove(item, withFiles = false)
        awaitState { it.isEmpty }
        model.restore(item.entry)

        assertEquals(item, awaitState { !it.isEmpty }.item("a.mp4"))
    }

    // It is asked for in the last moment before the stream is gone.
    @Test
    fun `knows how long a stream is, even when it is not running any more`() {
        open()
        val task = queue.add(video("Puffins"))
        assertNull(model.lengthOf(task))

        queue.report(task, Progress(secondsRecorded = 5_025))
        queue.report(task, Progress(Progress.Stage.Waiting))
        queue.fail(task)

        assertEquals(5_025, model.lengthOf(task))
    }

    @Test
    fun `knows how much there is of what has stopped`() {
        val task = video("Puffins")
        assertEquals(0L, runBlocking { model.sizeSoFar(listOf(task)) })

        val staging = library.staging(task.id, hidden = false).apply { create() }
        File(staging.parts, "Puffins.mp4.part").writeBytes(ByteArray(1_200))

        assertEquals(1_200L, runBlocking { model.sizeSoFar(listOf(task)) })
    }

    @Test
    fun `deletes a download with its file`() {
        val file = download("a.mp4")
        val other = download("b.mp4")
        open()

        val removal =
            model.remove(awaitState { it.items.size == 2 }.item("a.mp4"), withFiles = true)

        awaitState { it.items.size == 1 }
        assertFalse(file.exists())
        assertTrue(other.exists())
        assertEquals(true, runBlocking { removal.await() })
    }

    @Test
    fun `nothing leaves the list if the phone is too full for that`() {
        download("a.mp4")
        open()
        val item = awaitState { it.items.size == 1 }.item("a.mp4")

        isFull = true
        val removal = model.remove(item, withFiles = false)
        awaitState { removal.isCompleted }

        assertNull(runBlocking { removal.await() })
        assertEquals(setOf("a.mp4"), model.state.value?.items?.keys)
    }

    @Test
    fun `says so if a file cannot be deleted`() {
        // Nobody can delete a folder with something in it as if it were a file.
        val closed = folder.newFolder("closed").apply { resolve("inside").writeText("x") }
        startWith(video("b", TaskState.Completed(listOf(closed.path))))
        runBlocking { history.add(MediaInfo(title = "a"), listOf(closed.path), "https://a.b", "a") }
        open()
        val state = awaitState { it.items.size == 2 }

        val removals = state.items.values.map { model.remove(it, withFiles = true) }
        awaitState { it.items.size == 1 && removals.all { removal -> removal.isCompleted } }

        assertEquals(listOf(false, false), runBlocking { removals.map { it.await() } })
        assertEquals("The history still leads to it", setOf("a"), model.state.value?.items?.keys)
    }

    // The queue remembers what is done until the next start of the app. Without its entry in the
    // history it would come back as something that nobody wants to remember.
    @Test
    fun `a download that is in the history as well does not come back from the queue`() {
        open()
        val task = queue.add(video("a"))
        val file = download("a.mp4", task.id)
        queue.complete(task, file.path)
        val item = awaitState { it.items[task.id] is HomeItem.InHistory }.item(task.id)

        model.remove(item, withFiles = false)

        assertTrue(awaitState { it.items.isEmpty() }.isEmpty)
        assertEquals(emptyList<Task>(), queue.downloader.tasks.value)
    }

    @Test
    fun `files of a download without a history can be deleted too`() {
        val file = folder.newFile("secret.mp4")
        val kept = folder.newFile("kept.mp4")
        val tasks = listOf(file, kept).map { video(it.name, TaskState.Completed(listOf(it.path))) }
        startWith(*tasks.toTypedArray())
        open()
        val state = awaitState { it.items.size == 2 }

        model.remove(state.item(tasks[0].id), withFiles = true)
        model.remove(state.item(tasks[1].id), withFiles = false)

        awaitState { it.isEmpty && !file.exists() }
        assertTrue(kept.exists())
    }

    @Test
    fun `stops and starts a download`() {
        open()
        val task = queue.add(video("a"))

        model.cancel(task)
        val stopped = awaitState { it.kinds() == listOf(Kind.Stopped::class) }.item(task.id)
        assertFalse(queue.isRunning(task))

        model.restart((stopped as HomeItem.InQueue).task.id)
        awaitState { it.kinds() == listOf(Kind.Running::class) }
        assertTrue(queue.isRunning(task))
    }

    @Test
    fun `a report contains the log from the file`() {
        val task = queue.add(video("a"))
        logs.open(task.id).use { it.add("[debug] yt-dlp says something") }

        val report = runBlocking { model.reportAbout(task) }

        assertTrue(report, task.url in report)
        assertTrue(report, report.endsWith("[debug] yt-dlp says something"))
    }
}
