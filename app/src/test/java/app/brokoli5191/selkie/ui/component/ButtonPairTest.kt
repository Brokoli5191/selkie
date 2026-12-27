package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ButtonPairTest {
    @get:Rule val compose = createComposeRule()

    private val taps = mutableListOf<String>()

    private fun show(
        quiet: String = "Skip",
        strong: String = "Download",
        width: Dp = 312.dp,
        fontScale: Float = 1f,
        motion: Motion = Motion.Full,
    ) {
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale)
            CompositionLocalProvider(LocalDensity provides density) {
                SelkieTheme(motion = motion) {
                    Box(Modifier.width(width)) {
                        ButtonPair(
                            quiet = PairedAction(quiet) { taps += quiet },
                            strong =
                                PairedAction(strong, R.drawable.ic_download) { taps += strong },
                        )
                    }
                }
            }
        }
    }

    private fun bounds(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()

    private fun widths() = listOf("Skip", "Download").map { bounds(it).width }

    private fun hold(text: String) {
        compose.onNodeWithText(text).performTouchInput { down(center) }
        compose.waitForIdle()
    }

    private fun lines(text: String): Int {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult,
        ) {
            it(results)
        }
        return results.single().lineCount
    }

    @Test
    fun `the quiet one lies on the left and is smaller`() {
        show()

        val skip = bounds("Skip")
        val download = bounds("Download")
        assertEquals(0.dp, skip.left)
        assertTrue(skip.right < download.left)
        assertEquals(312.dp, download.right)
        assertTrue(skip.width < download.width)

        compose.onNodeWithText("Skip").performClick()
        compose.onNodeWithText("Download").performClick()
        assertEquals(listOf("Skip", "Download"), taps)
    }

    @Test
    fun `the one below the finger grows and the other one gives way`() {
        show()
        val (skip, download) = widths()

        hold("Skip")

        val (wideSkip, narrowDownload) = widths()
        assertTrue("$skip, $wideSkip", wideSkip > skip + 8.dp)
        assertEquals((skip + download).value, (wideSkip + narrowDownload).value, 0.5f)
    }

    @Test
    fun `no word is torn apart while the other button grows`() {
        show(fontScale = 2f)
        val (skip) = widths()

        hold("Skip")

        assertTrue(widths().first() > skip)
        assertEquals(1, lines("Download"))
    }

    @Test
    fun `nothing grows if the user wants less motion`() {
        show(motion = Motion.Reduced)
        val before = widths()

        hold("Skip")

        assertEquals(before, widths())
    }

    @Test
    fun `words that are too long lie on top of each other, the important one first`() {
        show(quiet = "Überspringen", strong = "Herunterladen", fontScale = 2f)

        val skip = bounds("Überspringen")
        val download = bounds("Herunterladen")
        assertTrue(download.bottom < skip.top)
        assertEquals(312.dp, download.width)
        assertEquals(312.dp, skip.width)
    }
}
