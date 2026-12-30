package app.brokoli5191.selkie.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.ProgressTracker
import app.brokoli5191.selkie.download.SteadyNumbers
import app.brokoli5191.selkie.download.recordedParts
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.component.READING_MILLIS
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RunningNumbersTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var progress by mutableStateOf<Progress?>(null)

    // What yt-dlp says about a fast download from YouTube changes fifteen times in a second.
    @Test
    fun `somebody can read the numbers of a fast download`() {
        show()
        compose.mainClock.autoAdvance = false
        val time = TestTimeSource()
        val tracker = ProgressTracker(time = time)
        val numbers = SteadyNumbers(time)
        val percent = Reading("%")
        val speed = Reading("/s")
        val timeLeft = Reading("left")
        recordedParts().forEach { (pause, line) ->
            time += pause
            var millis = pause.inWholeMilliseconds
            while (millis > 0) {
                val step = minOf(millis, LOOK_MILLIS)
                compose.mainClock.advanceTimeBy(step, ignoreFrameDuration = true)
                listOf(percent, speed, timeLeft).forEach { it.look() }
                millis -= step
            }
            compose.runOnUiThread {
                tracker.update(line)?.let { progress = numbers.steady(it) }
                Snapshot.sendApplyNotifications()
            }
        }

        // All of it takes twelve seconds.
        assertTrue("${percent.texts}", percent.texts.size in 10..14)
        assertTrue("${percent.shortest}", percent.shortest >= READING)
        assertTrue("${speed.texts}", speed.texts.size in 1..4)
        assertTrue("${speed.shortest}", speed.shortest >= 2.seconds)
        assertEquals(listOf("10\u00A0sec left", "5\u00A0sec left"), timeLeft.texts)
    }

    @Test
    fun `what happens next does not wait for the numbers`() {
        progress = Progress(fraction = 0.98f, bytesPerSecond = 14_000_000, secondsLeft = 5)
        show()
        progress = Progress(fraction = 0.99f, bytesPerSecond = 14_000_000, secondsLeft = 5)
        compose.waitForIdle()
        assertEquals("99%", textWith("%"))

        progress = Progress(Progress.Stage.Processing)
        compose.waitForIdle()

        assertEquals(List(3) { null }, listOf("%", "/s", "left").map(::textWith))
    }

    private fun show() = compose.setContent {
        SelkieTheme(fakeSettings()) {
            DownloadItem(
                item = HomeItem.InQueue(Samples.running),
                form = ItemForm.LargeCard,
                corners = SelkieShapes.Card,
                isFileGone = false,
                progress = { progress },
                actions = nobody<DownloadActions>(),
            )
        }
    }

    /** Every text that has stood in one place, and how long the shortest of them was there. */
    private inner class Reading(private val part: String) {
        val texts = mutableListOf<String>()
        var shortest = Duration.INFINITE
            private set

        private var since = 0L

        fun look() {
            val text = textWith(part) ?: return
            if (text == texts.lastOrNull()) return
            val now = compose.mainClock.currentTime
            if (texts.isNotEmpty()) shortest = minOf(shortest, (now - since).milliseconds)
            since = now
            texts += text
        }
    }

    /** A screen reader knows the whole text, and next to it stand the digits it consists of. */
    private fun textWith(part: String): String? =
        compose
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), true)
            .fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }
            .filter { part in it }
            .maxByOrNull(String::length)

    private companion object {
        const val LOOK_MILLIS = 50L

        /** Some looks come a little later than what has changed. */
        val READING = (READING_MILLIS - 2 * LOOK_MILLIS).milliseconds
    }
}
