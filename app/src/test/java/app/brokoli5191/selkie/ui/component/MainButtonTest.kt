package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainButtonTest {
    @get:Rule val compose = createComposeRule()

    private fun show(text: String, fontScale: Float, width: Dp = 328.dp) {
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale)
            CompositionLocalProvider(LocalDensity provides density) {
                SelkieTheme {
                    Column {
                        MainSplitButton(
                            text = text,
                            onClick = {},
                            isOpen = false,
                            onOpenChange = {},
                            moreLabel = "More",
                            modifier = Modifier.width(width),
                            icon = R.drawable.ic_download,
                        )
                    }
                }
            }
        }
    }

    private fun linesOf(text: String): List<String> {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult,
        ) {
            it(results)
        }
        val result = results.single()
        assertFalse("Something is cut off", result.hasVisualOverflow)
        return List(result.lineCount) {
            text.substring(result.getLineStart(it), result.getLineEnd(it)).trim()
        }
    }

    private fun bothParts(text: String) =
        listOf(compose.onNodeWithText(text), compose.onNodeWithContentDescription("More")).map {
            it.getUnclippedBoundsInRoot()
        }

    @Test
    fun `a long word shrinks before it is torn apart`() {
        show("Herunterladen", fontScale = 2f)

        assertEquals(listOf("Herunterladen"), linesOf("Herunterladen"))
    }

    @Test
    fun `several words get several lines`() {
        show("12 Videos herunterladen", fontScale = 2f)

        val lines = linesOf("12 Videos herunterladen")
        assertEquals(listOf("12 Videos", "herunterladen"), lines)
    }

    // On a narrow phone and in the largest letters.
    @Test
    fun `the longest thing that helps after an error fits`() {
        val text = "Trotzdem herunterladen"
        show(text, fontScale = 2f, width = 288.dp)

        assertEquals(listOf("Trotzdem", "herunterladen"), linesOf(text))
    }

    @Test
    fun `the round button stays round beside several lines`() {
        val text = "12 Videos herunterladen"
        show(text, fontScale = 2f)

        val (first, second) = bothParts(text)
        assertTrue("This needs two lines", first.bottom - first.top > 80.dp)
        assertEquals(64.dp, second.bottom - second.top)
        assertEquals(64.dp, second.right - second.left)
        val middles = listOf(first, second).map { (it.top + it.bottom).value / 2 }
        assertEquals(middles.first(), middles.last(), 0.5f)
        assertEquals(8.dp, second.left - first.right)
    }

    @Test
    fun `with usual letters it is as high as every main action`() {
        show("Download", fontScale = 1f)

        for (part in bothParts("Download")) assertEquals(64.dp, part.bottom - part.top)
    }
}
