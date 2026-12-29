package app.brokoli5191.selkie.ui.component

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What somebody hears who cannot see the seal. */
@RunWith(RobolectricTestRunner::class)
class SealProgressTest {
    @get:Rule val compose = createComposeRule()

    private var fraction by mutableStateOf<Float?>(null)
    private var isFinishing by mutableStateOf(false)

    private val progress
        get() =
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))

    private fun show(motion: Motion) = compose.setContent {
        SelkieTheme {
            CompositionLocalProvider(LocalMotion provides motion) {
                SealProgress(fraction, isFinishing = isFinishing)
            }
        }
    }

    @Test
    fun `says how much is there as soon as somebody knows`() {
        show(Motion.Full)
        progress.assertRangeInfoEquals(ProgressBarRangeInfo.Indeterminate)

        fraction = 0.4f
        progress.assertRangeInfoEquals(ProgressBarRangeInfo(0.4f, 0f..1f))

        // yt-dlp guesses the size of some videos too small.
        fraction = 1.2f
        progress.assertRangeInfoEquals(ProgressBarRangeInfo(1f, 0f..1f))

        isFinishing = true
        progress.assertRangeInfoEquals(ProgressBarRangeInfo.Indeterminate)
    }

    @Test
    fun `does not dive again when somebody scrolls back to it`() {
        compose.mainClock.autoAdvance = false
        fraction = 0.5f
        var isInView by mutableStateOf(true)
        compose.setContent {
            val states = rememberSaveableStateHolder()
            SelkieTheme {
                CompositionLocalProvider(LocalMotion provides Motion.Full) {
                    if (isInView) states.SaveableStateProvider("card") { SealProgress(fraction) }
                }
            }
        }
        fun pass(frames: Int) {
            Snapshot.sendApplyNotifications()
            repeat(frames) { compose.mainClock.advanceTimeByFrame() }
        }
        fun colors(): Int {
            pass(frames = 2)
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            return pixels.buffer.count { it != pixels.buffer.first() }
        }
        val below = colors()
        compose.mainClock.advanceTimeBy(3_000)
        val above = colors()
        assertTrue("$above should be more than $below", above > below * 1.2)

        isInView = false
        pass(frames = 2)
        isInView = true

        assertTrue(abs(colors() - above) < (above - below) / 2)
    }

    @Test
    fun `says the same without animations`() {
        show(Motion.None)

        fraction = 0.4f

        progress.assertRangeInfoEquals(ProgressBarRangeInfo(0.4f, 0f..1f))
    }
}
