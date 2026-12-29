package app.brokoli5191.selkie.ui.log

import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.service.TestQueue
import app.brokoli5191.selkie.service.video
import app.brokoli5191.selkie.ui.FakeUser
import app.brokoli5191.selkie.ui.navigation.RecordingNavigator
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class LogPageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    private val user = FakeUser()
    private val failed = video("Otters", TaskState.Failed(TestQueue.ERROR))
    private val queue = TestQueue(listOf(failed))
    private val version = Build.VERSION.SDK_INT

    // There is only one Android in the tests, so this one pretends to be older.
    private fun pretendToBe(version: Int) =
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", version)

    @After
    fun close() {
        pretendToBe(version)
        queue.close()
    }

    @Test
    fun `asks for the permission to save files before it tries again without it`() {
        pretendToBe(Build.VERSION_CODES.Q)
        user.isThinking = true
        queue.settle()
        val viewModel = LogViewModel(failed.id, queue.downloader, TaskLogs(folder.root))
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
                SelkieTheme { LogPage(failed.id, RecordingNavigator(), viewModel) }
            }
        }

        compose.onNodeWithText("Retry").performClick()
        queue.settle()
        assertEquals(listOf<Any?>(WRITE_EXTERNAL_STORAGE), user.questions)
        assertFalse(queue.isRunning(failed))

        compose.runOnUiThread(user::answer)
        queue.settle()
        assertTrue(queue.isRunning(failed))
    }
}
