package app.brokoli5191.selkie.ui.component

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieTheme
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
    fun `says the same without animations`() {
        show(Motion.None)

        fraction = 0.4f

        progress.assertRangeInfoEquals(ProgressBarRangeInfo(0.4f, 0f..1f))
    }
}
