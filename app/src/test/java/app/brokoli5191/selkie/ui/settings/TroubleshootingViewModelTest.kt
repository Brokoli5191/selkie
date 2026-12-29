package app.brokoli5191.selkie.ui.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.FakeTaskStore
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.TaskStore
import app.brokoli5191.selkie.download.TestQueue
import app.brokoli5191.selkie.download.task
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.storage.DeviceMediaLibrary
import app.brokoli5191.selkie.storage.Folders
import java.io.File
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TroubleshootingViewModelTest {
    @get:Rule val phone = TemporaryFolder()

    private lateinit var queue: TestQueue
    private lateinit var viewModel: TroubleshootingViewModel

    private val temporary
        get() = File(phone.root, "Selkie/.tmp")

    private val cache
        get() = File(phone.root, "cache")

    @After fun tearDown() = Dispatchers.resetMain()

    private fun runPageTest(
        store: TaskStore = FakeTaskStore(),
        isRead: Boolean = true,
        test: suspend TestScope.() -> Unit,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Application>()
        val folders =
            Folders(
                video = File(phone.root, "Selkie"),
                audio = File(phone.root, "Selkie/Audio"),
                images = File(phone.root, "Pictures"),
                hidden = File(phone.root, ".Selkie"),
                temporary = temporary,
            )
        queue = TestQueue(this, store, isRead = isRead)
        viewModel =
            TroubleshootingViewModel(
                library = DeviceMediaLibrary(context) { folders },
                downloader = queue.downloader,
                reports =
                    Reports(
                        InstalledYtDlp(File(phone.root, "yt-dlp")),
                        InstalledGalleryDl(File(phone.root, "gallery-dl")),
                    ),
                cache = cache,
                dispatcher = Dispatchers.Unconfined,
            )
        test()
    }

    private fun File.add(path: String, size: Int) =
        File(this, path).run {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(size))
        }

    private val stopped = task(2, TaskState.Canceled())

    /** Nobody has saved it yet. */
    private val recording =
        task(3, TaskState.Canceled())
            .copy(
                job = Task.Job.Media(DownloadPreferences(hiddenFolder = true)),
                recording = Task.Recording.Stopped,
            )

    private fun addFiles() {
        queue.enqueue(1)
        temporary.add("1/media/running.mp4.part", 1_000)
        temporary.add("2/media/stopped.mp4.part", 4_000)
        File(phone.root, ".Selkie/.tmp").add("3/media/live.mp4.part", 7_000)
        temporary.add("gone/media/video.mp4.part", 300)
        temporary.add("gone/info.json", 20)
        cache.add("youtube-nsig/abc.json", 50)
    }

    @Test
    fun `measures what is left`() =
        runPageTest(FakeTaskStore(listOf(stopped, recording))) {
            addFiles()
            assertEquals(Leftovers(cache = null, unfinished = null), viewModel.leftovers.value)

            viewModel.measure()
            runCurrent()

            val leftovers = Leftovers(cache = 50, unfinished = 4_320, recordings = 7_000)
            assertEquals(leftovers, viewModel.leftovers.value)
        }

    @Test
    fun `without the folders nothing is left`() = runPageTest {
        viewModel.measure()
        runCurrent()

        assertEquals(Leftovers(cache = 0, unfinished = 0), viewModel.leftovers.value)
        assertEquals(0L, viewModel.emptyCache())
        assertEquals(0L, viewModel.deleteUnfinished())
    }

    @Test
    fun `deletes the files of downloads that have stopped or are gone`() =
        runPageTest(FakeTaskStore(listOf(stopped, recording))) {
            addFiles()

            assertEquals(4_320L, viewModel.deleteUnfinished())

            assertEquals(listOf("1"), temporary.list()!!.asList())
            assertTrue(File(phone.root, ".Selkie/.tmp/3/media/live.mp4.part").exists())
            assertEquals(stopped, queue.taskOf(2))
            val leftovers = Leftovers(cache = 50, unfinished = 0, recordings = 7_000)
            assertEquals(leftovers, viewModel.leftovers.value)
        }

    @Test
    fun `nothing is gone before the list has been read`() =
        runPageTest(FakeTaskStore(listOf(recording)), isRead = false) {
            File(phone.root, ".Selkie/.tmp").add("3/media/live.mp4.part", 1_000)
            temporary.add("gone/media/video.mp4.part", 300)

            assertEquals(300L, viewModel.deleteUnfinished())

            assertTrue(File(phone.root, ".Selkie/.tmp/3/media/live.mp4.part").exists())
        }

    @Test
    fun `empties the cache, but leaves the folder`() = runPageTest {
        cache.add("youtube-nsig/abc.json", 50)
        cache.add("youtube-sigfuncs/js/def.json", 7)

        assertEquals(57L, viewModel.emptyCache())

        assertEquals(emptyList<String>(), cache.list()!!.asList())
        assertEquals(Leftovers(cache = 0, unfinished = 0), viewModel.leftovers.value)
    }

    @Test
    fun `knows the versions for a report`() = runPageTest {
        val versions = viewModel.versions()

        for (name in listOf("Selkie", "yt-dlp", "Android")) assertTrue(name, name in versions)
    }
}
