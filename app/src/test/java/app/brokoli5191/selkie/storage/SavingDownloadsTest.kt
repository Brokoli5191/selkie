package app.brokoli5191.selkie.storage

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.ConnectionSettings
import app.brokoli5191.selkie.download.Connections
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.FakeYtDlp
import app.brokoli5191.selkie.download.LookupRetries
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaRunner
import app.brokoli5191.selkie.download.PartDownloader
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskRunner
import app.brokoli5191.selkie.download.YtDlpArguments
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.FakeGalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.PostPart
import java.io.File
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What happens to a download when saving it does not go as planned. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [FakeGallery::class, ShadowDocumentsProvider::class])
class SavingDownloadsTest {
    private object NoConnections : Connections {
        override suspend fun <T> use(block: suspend (ConnectionSettings) -> T): T =
            block(ConnectionSettings())
    }

    private object NoUpdates : TaskRunner.Updates {
        override fun found(info: MediaInfo, images: List<PostPart>?) = Unit

        override fun progress(progress: Progress) = Unit
    }

    @get:Rule val phone = TemporaryFolder()

    private lateinit var folders: Folders
    private val library =
        DeviceMediaLibrary(ApplicationProvider.getApplicationContext<Application>()) { folders }
    private val history = mutableListOf<String>()
    private val task = Task("https://example.com/1", Task.Job.Media(DownloadPreferences()))

    private val ytDlp = FakeYtDlp { arguments, _ ->
        val folder = arguments.first { it.startsWith("home:") }.removePrefix("home:")
        File(folder, "Clip.mp4").writeText("video")
        ProcessOutput(0)
    }

    private val runner by lazy {
        MediaRunner(
            ytDlp = ytDlp,
            arguments = YtDlpArguments("certificates") { false },
            connections = NoConnections,
            retries = LookupRetries({ true }),
            images =
                PartDownloader(
                    FakeGalleryDl { error("There are no pictures") },
                    GalleryDlArguments("ffmpeg", File("/cache")),
                    NoConnections,
                    isOnline = { true },
                ),
            library = library,
            logs = TaskLogs(File(phone.root, "logs")),
            knownInfo = { _, _, _ -> null },
            remember = { _, _, files, _ -> history += files },
        )
    }

    @Before
    fun chooseFolders() {
        FakeGallery.reset()
        val downloads = File(phone.root, "Download")
        folders =
            Folders(
                video = downloads,
                audio = downloads,
                images = downloads,
                hidden = File(downloads, ".hidden"),
                temporary = File(downloads, "tmp"),
            )
    }

    @Test
    fun `a card that the app may not use any more is a problem of the folder`() = runTest {
        val card = FakeSdCard.insert(phone.newFolder("card"))
        card.beforeCreate = { throw SecurityException("Permission Denial: writing ...") }
        folders = folders.copy(sdCard = card.tree)

        val result = runCatching { runner.run(task, NoUpdates) }

        val failed = result.getOrNull() as? TaskRunner.Result.Failed
        assertEquals("$result", ErrorCategory.FolderProblem, failed?.error?.category)
    }

    @Test
    fun `a folder that cannot be created is a problem of the folder`() = runTest {
        folders = folders.copy(temporary = File("/proc/selkie/.tmp"))

        val result = runner.run(task, NoUpdates) as TaskRunner.Result.Failed

        assertEquals(ErrorCategory.FolderProblem, result.error.category)
    }

    // The gallery can take up to ten seconds to answer.
    @Test
    fun `a download that is canceled while it is announced is not lost`() = runTest {
        FakeGallery.answers = false
        val job = launch { runner.run(task, NoUpdates) }
        FakeGallery.asked.await()

        job.cancelAndJoin()

        val staged = File(library.staging(task.id, hidden = false).media, "Clip.mp4")
        assertTrue(File(folders.video, "Clip.mp4").exists() || staged.exists())
        assertTrue(
            "neither in the history nor ready for the next attempt",
            history.isNotEmpty() || staged.exists(),
        )
    }
}
