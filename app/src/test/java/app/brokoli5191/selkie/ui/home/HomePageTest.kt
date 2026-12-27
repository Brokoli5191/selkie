package app.brokoli5191.selkie.ui.home

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.database.AppDatabase
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.gallery.InstalledGalleryDl
import app.brokoli5191.selkie.history.History
import app.brokoli5191.selkie.net.LocalNetwork
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.service.video
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.FakeUser
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.RecordingNavigator
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.update.AppUpdates
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomePageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
    private val user = FakeUser()
    private val blocked = video("Otters", TaskState.Failed(TaskError.ofLocalNetwork()))
    private val queue = TestQueue(listOf(blocked))

    private fun show() {
        val savedFiles = SavedFiles(app)
        val viewModel =
            HomeViewModel(
                appScope = queue.scope,
                downloader = queue.downloader,
                history = History(database.history(), savedFiles),
                savedFiles = savedFiles,
                logs = TaskLogs(File(folder.root, "logs")),
                reports =
                    Reports(
                        InstalledYtDlp(File(folder.root, "yt-dlp")),
                        InstalledGalleryDl(File(folder.root, "gallery-dl")),
                    ),
                updates = AppUpdates(app, fakeSettings()),
            )
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
                SelkieTheme { HomePage(RecordingNavigator(), viewModel, fakeSettings()) }
            }
        }
    }

    @After
    fun close() {
        queue.close()
        database.close()
    }

    private fun tap(text: String) {
        // The list comes from the database, which takes a moment.
        compose.waitUntil(timeoutMillis = 10_000) {
            queue.settle()
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasText(text)).performClick()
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
}
