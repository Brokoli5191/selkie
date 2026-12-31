package app.brokoli5191.selkie.ui.home

import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.app.Application
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.database.AppDatabase
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.MediaStream
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.net.LocalNetwork
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.service.video
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.storage.FreeSpace
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.storage.libraryIn
import app.brokoli5191.selkie.ui.FakeUser
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.RecordingNavigator
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.update.AppUpdateViewModel
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.AppVersion
import app.brokoli5191.selkie.update.FakeReleases
import app.brokoli5191.selkie.util.ProjectLinks
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class HomePageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    @get:Rule val github = FakeReleases()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
    private val user = FakeUser()
    private val blocked = video("Otters", TaskState.Failed(TaskError.ofLocalNetwork()))

    private val lanterns = File(app.filesDir, "Lanterns.mp4").apply { writeText("light") }

    /** Not in the history. What yt-dlp has said about its size is only an estimate. */
    private val secret =
        video("Lanterns", TaskState.Completed(listOf(lanterns.path), size = 84_000_000))
            .copy(info = MediaInfo(streams = listOf(MediaStream(size = 120_000_000))))

    /** An error has stopped it, and nobody has saved what there is of it. */
    private val stream =
        video("Puffins", TaskState.Failed(TestQueue.ERROR)).copy(recording = Task.Recording.Running)
    private val queue = TestQueue(listOf(blocked, secret, stream))
    private val settings = fakeSettings()
    private val updates =
        AppUpdates(
            context = app,
            settings = settings,
            client = github.client(),
            installed = AppVersion(1, 0, 0),
        )
    private val navigator = RecordingNavigator()
    private val savedFiles = SavedFiles(app)
    private val history = History(database.history(), savedFiles)
    private val library by lazy { libraryIn(folder.root) }

    private fun show() {
        val viewModel =
            HomeViewModel(
                appScope = queue.scope,
                downloader = queue.downloader,
                history = history,
                savedFiles = savedFiles,
                logs = TaskLogs(File(folder.root, "logs")),
                reports =
                    Reports(
                        InstalledYtDlp(File(folder.root, "yt-dlp")),
                        InstalledGalleryDl(File(folder.root, "gallery-dl")),
                    ),
                library = library,
            )
        val appUpdate = AppUpdateViewModel(updates, settings, queue.scope, queue.downloader)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
                SelkieTheme {
                    HomePage(
                        navigator = navigator,
                        viewModel = viewModel,
                        appUpdate = appUpdate,
                        settings = settings,
                    )
                }
            }
        }
    }

    private val version = Build.VERSION.SDK_INT

    // There is only one Android in the tests, so this one pretends to be older.
    private fun pretendToBe(version: Int) =
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", version)

    @After
    fun close() {
        pretendToBe(version)
        queue.close()
        database.close()
    }

    private fun await(text: String): SemanticsNodeInteraction {
        // The list comes from the database, which takes a moment.
        compose.waitUntil(timeoutMillis = 10_000) {
            queue.settle()
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNode(hasText(text))
    }

    private fun tap(text: String) {
        await(text).performClick()
        queue.settle()
    }

    @Test
    fun `a download from a device at home goes on once the user agrees`() {
        show()

        tap("Allow")

        assertEquals(listOf(LocalNetwork.PERMISSION), user.questions)
        assertTrue(queue.isRunning(blocked))
    }

    @Test
    fun `it does not begin again if the user refuses`() {
        user.saysYes = false
        show()

        tap("Allow")

        assertFalse(queue.isRunning(blocked))
    }

    @Test
    fun `nobody has to wait until Selkie tries again by itself`() {
        val waiting = TaskState.WaitingForNetwork(TaskState.Reason.NoAnswer)
        val task = queue.add(video("Herons", waiting))
        assertFalse(queue.isRunning(task))
        show()

        tap("Try now")

        assertTrue(queue.isRunning(task))
    }

    /** What was read is only an error of this start, so it has to fail while the app is open. */
    private fun failWithoutPython(task: Task) {
        val error = TestQueue.ERROR.copy(category = ErrorCategory.PythonStillDoesNotStart)
        queue.fail(task, error)
    }

    @Test
    fun `if nothing helps, Selkie leads to where its files are`() {
        val task = queue.add(video("Herons"))
        failWithoutPython(task)
        show()

        tap("Download Selkie")

        assertEquals(
            ProjectLinks.RELEASES,
            shadowOf(compose.activity).nextStartedActivity.dataString,
        )
        assertFalse(queue.isRunning(task))
        // Whoever thinks that it is worth it can still try again. The latest download is the first.
        compose.onAllNodesWithContentDescription("Retry").onFirst().performClick()
        queue.settle()
        assertTrue(queue.isRunning(task))
        assertTrue(queue.repair.mayUnpack)
    }

    @Test
    fun `nobody has to wait until a website has had its break`() {
        val refusal =
            TaskError.of(
                ErrorCategory.Network,
                "HTTP Error 429",
                TaskError.Step.Download,
                asksForBreak = true,
            )
        val task = queue.add(video("Herons"))
        queue.fail(task, refusal)
        assertFalse(queue.isRunning(task))
        show()

        await("example.com needs a break").assertExists()
        tap("Try now")

        assertTrue(queue.isRunning(task))
    }

    @Test
    fun `whoever does not mind can use a hotspot for a download`() {
        queue.network.value = NetworkState(isConnected = true, isMetered = true, isWifi = true)
        val task = queue.add(video("Herons"))
        assertFalse(queue.isRunning(task))
        show()

        await("This Wi-Fi counts as mobile data").assertExists()
        tap("Use it anyway")

        assertTrue(queue.isRunning(task))
    }

    @Test
    fun `a full phone shows where somebody can make room`() {
        val waiting = TaskState.WaitingForSpace(needed = 2_000_000_000, missing = 1_200_000_000)
        queue.freeSpace = FreeSpace(800_000_000)
        val tasks = List(2) { queue.add(video("Herons $it", waiting)) }
        show()

        tap("Free up space")

        val page = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_INTERNAL_STORAGE_SETTINGS, page.action)
        assertFalse(tasks.any(queue::isRunning))
    }

    @Test
    fun `whoever knows better than Selkie does not have to wait for space`() {
        queue.freeSpace = FreeSpace(0)
        val task = queue.add(video("Herons", TaskState.WaitingForSpace(needed = 2_000_000_000)))
        show()

        await("Herons").press()
        compose.onNodeWithText("Try now").press()
        compose.waitForIdle()
        queue.settle()

        assertTrue(queue.isRunning(task))
    }

    @Test
    fun `one tap lets everything go on that was canceled`() {
        val tasks = List(2) { queue.add(video("Herons $it")) }
        queue.downloader.cancelAll()
        show()

        tap("Resume all")

        assertTrue(tasks.all(queue::isRunning))
        assertFalse(queue.isRunning(blocked))
    }

    @Test
    fun `asks for the permission to save files before anything goes on without it`() {
        pretendToBe(Build.VERSION_CODES.Q)
        shadowOf(app.packageManager)
            .setShouldShowRequestPermissionRationale(WRITE_EXTERNAL_STORAGE, true)
        val tasks = List(2) { queue.add(video("Herons $it")) }
        queue.downloader.cancelAll()
        user.saysYes = false
        show()

        tap("Resume all")
        assertEquals(listOf<Any?>(WRITE_EXTERNAL_STORAGE), user.questions)
        assertFalse(tasks.any(queue::isRunning))
        await("Selkie is not allowed to save files.").assertExists()

        user.saysYes = true
        compose.onNodeWithContentDescription("Retry").performClick()
        queue.settle()
        assertEquals(List<Any?>(2) { WRITE_EXTERNAL_STORAGE }, user.questions)
        assertTrue(queue.isRunning(stream))

        tap("Resume all")
        assertEquals(2, user.questions.size)
        assertTrue(tasks.all(queue::isRunning))
    }

    @Test
    fun `a single download needs no second button`() {
        queue.downloader.remove(stream.id)
        queue.add(video("Herons"))
        queue.downloader.cancelAll()
        show()

        await("Herons").assertExists()
        compose.onNodeWithContentDescription("Resume").assertExists()
        compose.onNodeWithText("Resume all").assertDoesNotExist()
    }

    @Test
    fun `a download that is not in the history shows how large its files are`() {
        val size = "84\u00A0MB"
        show()
        await("Video, $size").assertExists()

        compose.onNodeWithContentDescription("More about Lanterns").press()
        compose.onNode(hasText("Size") and hasText(size)).assertExists()

        compose.onNodeWithText("Remove").press()
        compose.waitForIdle()
        compose.onNode(hasText("Delete the file as well") and hasText(size)).assertExists()
        compose.onNodeWithText("Remove from the list?").assertExists()
    }

    private fun addPart(task: Task, size: Int) =
        File(folder.root, ".tmp/${task.id}/media/a.mp4.part").run {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(size))
        }

    @Test
    fun `whoever removes a stopped download knows how much there is of it`() {
        addPart(blocked, 3_000_000)
        show()

        await("Otters").press()
        await("So far").assertExists()
        compose.onNodeWithText("Remove").press()

        await("Also deletes the 3.0\u00A0MB downloaded so far.").assertExists()
    }

    @Test
    fun `stopped downloads can leave the list together, but not a recording`() {
        val failed = video("Herons", TaskState.Failed(TestQueue.ERROR))
        queue.downloader.enqueue(failed)
        for (task in listOf(blocked, failed)) addPart(task, 2_000_000)
        show()

        await("Herons").assertExists()
        compose.onNodeWithContentDescription("Remove all").press()
        await("Remove 2 downloads from the list?").assertExists()
        compose.onNodeWithText("Also deletes the 4.0\u00A0MB downloaded so far.").assertExists()
        compose.onNodeWithText("Recordings that are not saved yet stay in the list.").assertExists()
        compose.onNodeWithText("Remove").press()
        queue.settle()

        assertEquals(setOf(secret, stream), queue.downloader.tasks.value.toSet())
    }

    @Test
    fun `a recording that is not saved says that it will be deleted`() {
        val staging = library.staging(stream.id, hidden = false).apply { create() }
        File(staging.parts, "Puffins.mp4.part").writeBytes(ByteArray(1_200))
        show()

        await("Puffins").press()
        compose.onNodeWithText("Remove").press()
        await("Delete the recording?").assertExists()
        compose.onNodeWithText("It is 1.2\u00A0kB in size.").assertExists()

        compose.onNodeWithText("Delete").press()
        queue.settle()
        assertEquals(setOf(blocked, secret), queue.downloader.tasks.value.toSet())
    }

    @Test
    fun `what was only taken off the list can come back`() {
        val file = folder.newFile("Otters.mp4")
        runBlocking {
            history.add(MediaInfo(title = "Rain"), listOf(file.path), "https://example.com", "1")
        }
        show()

        await("Rain")
        compose.onNodeWithContentDescription("More about Rain").press()
        compose.onNodeWithText("Remove").press()
        compose.waitForIdle()
        compose.onNodeWithText("Remove").press()
        await("1 download removed").assertExists()
        compose.onNodeWithText("Rain").assertDoesNotExist()
        assertTrue(file.exists())

        tap("Undo")
        await("Rain").assertExists()
    }

    @Test
    fun `a new version can be skipped, and the message takes that back`() {
        github.publish("1.1.0")
        runBlocking { updates.check() }
        show()

        tap("Skip")
        compose.waitUntil { compose.onAllNodes(hasText("Skip")).fetchSemanticsNodes().isEmpty() }
        assertEquals("1.1.0", settings[Memory.SkippedApp])
        compose.onNode(hasText("Version 1.1.0 skipped")).assertExists()

        tap("Undo")
        tap("Selkie 1.1.0 is out")
        assertEquals(listOf<Route>(Route.Updates), navigator.opened)
    }
}
