package app.brokoli5191.selkie.ui.log

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test

class LogScreenshots(look: Look) : ScreenshotTest(look) {
    private val start =
        """
        [Example] Extracting URL: https://example.com/watch?v=sea-caves
        [Example] sea-caves: Downloading webpage
        [Example] sea-caves: Downloading player information
        WARNING: [Example] sea-caves: Some formats are missing because the website did not send them
        [info] sea-caves: Downloading 1 format(s): 248+251
        [download] Destination: /data/user/0/app.brokoli5191.selkie/cache/tasks/sea-caves/How sea caves are made [sea-caves].f248.webm
        """
            .trimIndent()
            .lines()

    private val end =
        (1..40).map { "[debug] Trying the address of player $it" } +
            "[Example] 1: Downloading player information" +
            "ERROR: [Example] 1: This video is not available"

    private fun log(
        name: String,
        task: Task,
        lines: List<String>,
        progress: Progress? =
            Progress(fraction = 0.64f, bytesPerSecond = 3_400_000, secondsLeft = 95),
        prepare: () -> Unit = {},
    ) {
        show {
            SelkieTheme(selkieColors(look.isDark)) {
                LogScreen(task, { progress }, LogText(lines), nobody(), SnackbarHostState())
            }
        }
        prepare()
        photograph("log/$name")
    }

    @Test fun running() = log("running", Samples.running, start)

    @Test
    fun recording() {
        val amount = Progress(secondsRecorded = 5025, bytesRecorded = 1_200_000_000)
        log("recording", Samples.recording, start, progress = amount)
    }

    @Test fun failed() = log("failed", Samples.failed, end)

    @Test
    fun scrolledUp() =
        log("scrolled_up", Samples.running, start + end) {
            compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeDown() }
        }

    @Test
    fun waiting() = log("waiting", Samples.task("Rain on a tin roof", "Quiet Hours"), emptyList())

    @Test
    fun gone() =
        log(
            name = "gone",
            task = Samples.running.copy(state = TaskState.Canceled(0.4f, isInterrupted = true)),
            lines = emptyList(),
        )
}
