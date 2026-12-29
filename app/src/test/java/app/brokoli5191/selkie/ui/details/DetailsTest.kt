package app.brokoli5191.selkie.ui.details

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DetailsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var task by mutableStateOf(Samples.running)

    private fun show(task: Task) {
        this.task = task
        compose.setContent {
            SelkieTheme { Sheet(onClosed = {}) { TaskDetails(this.task, nobody(), it) } }
        }
    }

    private fun failed(error: TaskError) = Samples.failed.copy(state = TaskState.Failed(error))

    @Test
    fun `calls the codec by its usual name`() {
        show(Samples.running)

        compose.onNodeWithText("1080p, VP9, webm").assertExists()
    }

    @Test
    fun `offers another try unless that cannot help`() {
        show(failed(Samples.error(ErrorCategory.StorageFull)))
        compose.onNodeWithText("Retry").assertExists()

        task = failed(Samples.error(ErrorCategory.Drm))
        compose.waitForIdle()
        compose.onNodeWithText("Copy protection").assertExists()
        compose.onNodeWithText("Retry").assertDoesNotExist()
        compose.onNodeWithText("Show log").assertExists()
    }

    @Test
    fun `a full phone is no reason to do anything but make room`() {
        val waiting = TaskState.WaitingForSpace(needed = 2_000_000_000, missing = 1_200_000_000)
        show(Samples.running.copy(state = waiting))

        compose.onNodeWithText("Needs 1.2\u00A0GB more").assertExists()
        compose.onNodeWithText("it goes on by itself", substring = true).assertExists()
        for (action in listOf("Free up space", "Cancel download", "Try now")) {
            compose.onNodeWithText(action).assertExists()
        }

        // The others need the space now, and that ends by itself.
        task = task.copy(state = waiting.copy(missing = null))
        compose.waitForIdle()
        compose.onNodeWithText("Waiting for space").assertExists()
    }

    @Test
    fun `what is left of a recording can be given up while it waits for space`() {
        val waiting = TaskState.WaitingForSpace(needed = 2_000_000_000)
        show(Samples.recording.copy(state = waiting))
        compose.onNodeWithText("Stop recording").assertExists()

        task = task.copy(recording = Task.Recording.Stopped)
        compose.waitForIdle()
        compose.onNodeWithText("Cancel download").assertIsEnabled()
    }

    @Test
    fun `quotes the program if Selkie does not know the error`() {
        val message = "ERROR: [TikTok] 7: Your IP address is blocked from accessing this post"
        show(failed(TaskError(message = message, step = TaskError.Step.LookUp)))

        compose
            .onNodeWithText("yt-dlp says: “Your IP address is blocked from accessing this post”")
            .assertExists()
    }
}
