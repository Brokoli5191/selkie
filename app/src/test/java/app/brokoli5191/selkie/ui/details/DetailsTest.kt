package app.brokoli5191.selkie.ui.details

import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.WebsiteBreak
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.text.assertSays
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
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

    private fun left(text: String) =
        compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().left

    /** Close to the upper edge of a button, where no letters are. */
    private fun colorOf(button: String): Color =
        compose.onNodeWithText(button).captureToImage().toPixelMap().run { this[width / 2, 4] }

    @Test
    fun `calls the codec by its usual name`() {
        show(Samples.running)

        compose.onNodeWithText("1080p, VP9, webm").assertExists()
    }

    @Test
    fun `names each website of a command once`() {
        val links = listOf("https://a.example/1", "https://a.example/2", "https://b.example/3")
        val job = Task.Job.Command(CommandTemplate(id = 1, name = "Everything", template = "-x"))
        show(Task(url = links.joinToString("\n"), job = job, state = TaskState.Canceled()))

        compose.onNodeWithText("a.example, b.example").assertExists()
    }

    @Test
    fun `whatever is not on a card has the same edge`() {
        show(Samples.running)

        assertEquals(left("Website"), left(Samples.running.title))
    }

    @Test
    fun `only what is lost for good is red`() {
        var canUndo by mutableStateOf(true)
        lateinit var colors: ColorScheme
        compose.setContent {
            SelkieTheme {
                colors = MaterialTheme.colorScheme
                RemoveDialog(fileCount = 1, size = 42, {}, {}, canUndo = canUndo)
            }
        }
        assertEquals(colors.primary, colorOf("Remove"))

        compose.onNodeWithText("Delete the file as well").performClick()
        assertEquals(colors.error, colorOf("Delete"))
        compose.onNodeWithText("Delete the file as well").performClick()
        assertEquals(colors.primary, colorOf("Remove"))

        canUndo = false
        compose.waitForIdle()
        assertEquals(colors.error, colorOf("Remove"))
    }

    @Test
    fun `says how much of a stream there is`() =
        assertSays(
            "It is 1 hour, 24 minutes long and 1.2 GB in size.",
            "Sie ist 1 Stunde, 24 Minuten lang und 1,2 GB groß.",
        ) {
            Recorded(seconds = 5_025, bytes = 1_200_000_000).text()!!
        }

    @Test
    fun `says only what it knows about a stream`() {
        assertSays("It is 1.2 GB in size.", "Sie ist 1,2 GB groß.") {
            Recorded(seconds = null, bytes = 1_200_000_000).text()!!
        }
    }

    @Test
    fun `says nothing about a stream that has only begun`() {
        assertSays("null", "null") { "${Recorded(seconds = null, bytes = null).text()}" }
    }

    @Test
    fun `nobody has to wait until a website has had its break`() {
        val waiting = Samples.waiting.first()
        show(waiting.copy(websiteBreak = WebsiteBreak("example.com", until = Long.MAX_VALUE)))
        compose.onNodeWithText("Try now").assertExists()

        task = waiting

        compose.onNodeWithText("Try now").assertDoesNotExist()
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
    fun `says how much there is of a download that has stopped`() {
        this.task = Samples.running
        compose.setContent {
            SelkieTheme { Sheet(onClosed = {}) { TaskDetails(task, nobody(), it, 340_000_000) } }
        }
        compose.onNodeWithText("Already there").assertDoesNotExist()

        task = task.copy(state = TaskState.Canceled(0.6f))
        compose.waitForIdle()
        compose.onNode(hasText("Already there") and hasText("340\u00A0MB")).assertExists()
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
