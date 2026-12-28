package app.brokoli5191.selkie.ui.log

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.ui.Finger
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.component.DoubleTapsCountOnce
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LogScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var task by mutableStateOf<Task?>(Samples.running)
    private var text by mutableStateOf(LogText(lines(1..200)))
    private var progress by mutableStateOf(Progress(fraction = 0.5f))
    private val events = mutableListOf<String>()

    private val actions =
        object : LogActions {
            override fun back() {
                events += "back"
            }

            override fun copy(log: LogText) {
                events += "copy ${log.lines.size}"
            }

            override fun share(log: LogText) {
                events += "share ${log.lines.size}"
            }

            override fun cancel() {
                events += "cancel"
            }

            override fun restart() {
                events += "restart"
            }
        }

    private fun lines(numbers: IntRange) = numbers.map { "line $it" }

    private fun show() {
        compose.setContent {
            SelkieTheme(selkieColors(isDark = false)) {
                DoubleTapsCountOnce {
                    LogScreen(
                        task,
                        { progress },
                        text,
                        actions,
                        SnackbarHostState(),
                    )
                }
            }
        }
    }

    private fun print(numbers: IntRange) {
        text = text.changedTo(lines(numbers))
        compose.waitForIdle()
    }

    private val list
        get() = compose.onNode(hasScrollToIndexAction())

    /** The first and the last line that somebody can see. */
    private fun linesInView(): Pair<String, String> {
        val inView =
            compose
                .onAllNodes(hasText("line ", substring = true))
                .fetchSemanticsNodes()
                // A list also keeps some rows ready that have no place yet.
                .filter { it.layoutInfo.isPlaced && it.boundsInRoot.height > 0 }
                .sortedBy { it.boundsInRoot.top }
                .map { it.config[SemanticsProperties.Text].single().text }
        return inView.first() to inView.last()
    }

    @Test
    fun `the end stays in view while the log grows`() {
        show()
        assertEquals("line 200", linesInView().second)

        print(1..20_000)

        assertEquals("line 20000", linesInView().second)
        compose.onNodeWithText("To the end").assertDoesNotExist()
    }

    @Test
    fun `whoever scrolls up stays there`() {
        show()
        list.performTouchInput { swipeDown() }
        val before = linesInView()
        assertNotEquals("line 200", before.second)

        print(1..1_000)

        assertEquals(before, linesInView())
        compose.onNodeWithText("To the end").assertIsDisplayed()
    }

    @Test
    fun `lines that vanish at the beginning move nothing`() {
        show()
        list.performTouchInput { swipeDown(endY = bottom, durationMillis = 1_000) }
        val before = linesInView()

        print(21..220)
        assertEquals(before, linesInView())

        // A list finds its place by itself only if fewer than a hundred rows vanish at once.
        print(131..2_130)
        assertEquals(before, linesInView())

        // Now they are gone, so it is the beginning that comes closest.
        print(501..2_500)
        assertEquals("line 501", linesInView().first)
    }

    @Test
    fun `a button leads back to the end`() {
        show()
        list.performTouchInput { swipeDown() }
        compose.onNodeWithText("To the end").performClick()

        assertEquals("line 200", linesInView().second)
        compose.onNodeWithText("To the end").assertDoesNotExist()

        print(1..300)
        assertEquals("line 300", linesInView().second)
    }

    @Test
    fun `whoever scrolls back down follows the end again`() {
        show()
        list.performTouchInput { swipeDown(durationMillis = 1_000) }
        print(1..210)
        repeat(3) { list.performTouchInput { swipeUp() } }

        print(1..300)

        assertEquals("line 300", linesInView().second)
    }

    @Test
    fun `nothing moves while somebody selects a line`() = select {
        performTouchInput { longClick() }
    }

    @Test
    fun `nothing moves after a double tap on a word`() = select {
        val finger = Finger(compose)
        finger.letPass(400)
        finger.tapTwice(this, pause = 100)
    }

    private fun select(touch: SemanticsNodeInteraction.() -> Unit) {
        show()
        val before = linesInView().first
        compose.onNodeWithText("line 200").touch()

        print(1..300)
        assertEquals(before, linesInView().first)

        compose.onNodeWithText("To the end").performClick()
        print(1..400)
        assertEquals("line 400", linesInView().second)
    }

    @Test
    fun `a new attempt is shown from its end`() {
        show()
        list.performTouchInput { swipeDown() }

        text = text.changedTo(emptyList())
        compose.waitForIdle()
        print(1..300)

        assertEquals("line 300", linesInView().second)
    }

    @Test
    fun `the end is in view with more or less space`() {
        task = Samples.running.copy(state = TaskState.Queued)
        show()
        val before = linesInView()

        task = Samples.running
        compose.waitForIdle()

        assertNotEquals(before, linesInView())
        assertEquals("line 200", linesInView().second)
    }

    @Test
    fun `what can be done depends on the state`() {
        show()
        compose.onNodeWithText("Cancel download").performClick()
        task = Samples.failed
        compose.onNodeWithText("Retry").performClick()
        task = Samples.running.copy(state = TaskState.Canceled(0.4f))
        compose.onNodeWithText("Resume").performClick()
        assertEquals(listOf("cancel", "restart", "restart"), events)

        task = Samples.running.copy(state = TaskState.Completed(listOf("/video.mp4")))
        compose.onNodeWithText("Finished").assertIsDisplayed()
        listOf("Cancel download", "Retry", "Resume").forEach {
            compose.onNodeWithText(it).assertDoesNotExist()
        }
    }

    @Test
    fun `there is no other try against copy protection`() {
        task = Samples.failed.copy(state = TaskState.Failed(Samples.error(ErrorCategory.Drm)))
        show()

        compose.onNodeWithText("Copy protection").assertIsDisplayed()
        compose.onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test
    fun `a recording can be stopped once`() {
        task = Samples.recording
        show()
        compose.onNodeWithText("Stop recording").performClick()
        assertEquals(listOf("cancel"), events)

        task = Samples.recording.copy(recording = Task.Recording.Stopped)
        compose.onNodeWithText("Stop recording").assertIsNotEnabled()
    }

    @Test
    fun `says how long and how large a recording is`() {
        task = Samples.recording
        progress = Progress(secondsRecorded = 5025, bytesRecorded = 1_200_000_000)
        show()

        compose.onNodeWithText("1:23:45, 1.2\u00A0GB").assertExists()
    }

    @Test
    fun `hands over all lines`() {
        show()
        compose.onNodeWithContentDescription("Copy everything").performClick()
        compose.onNodeWithContentDescription("Share").performClick()

        assertEquals(listOf("copy 200", "share 200"), events)
    }

    @Test
    fun `says why there is nothing`() {
        text = LogText()
        show()
        compose.onNodeWithText("The log is still empty.").assertExists()
        compose.onNodeWithContentDescription("Copy everything").assertDoesNotExist()

        // It had not even begun.
        task = Samples.running.copy(state = TaskState.Canceled())
        compose.onNodeWithText("This log is gone").assertDoesNotExist()

        task = Samples.running.copy(state = TaskState.Canceled(isInterrupted = true))
        compose.onNodeWithText("This log is gone").assertExists()

        task = null
        compose.onNodeWithText("This log is gone").assertExists()
        compose.onNodeWithText("Log").assertExists()
    }
}
