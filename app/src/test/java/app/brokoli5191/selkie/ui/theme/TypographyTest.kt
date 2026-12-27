package app.brokoli5191.selkie.ui.theme

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.service.joined
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TypographyTest {
    @get:Rule val compose = createComposeRule()

    private var text by mutableStateOf("")
    private var layout by mutableStateOf(LayoutDirection.Ltr)
    private lateinit var result: TextLayoutResult

    private fun show(style: @Composable () -> TextStyle) = compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides layout) {
            SelkieTheme {
                Text(
                    text = text,
                    modifier = Modifier.width(220.dp),
                    onTextLayout = { result = it },
                    style = style(),
                )
            }
        }
    }

    private fun draw(text: String, layout: LayoutDirection): TextLayoutResult {
        this.text = text
        this.layout = layout
        compose.waitForIdle()
        return result
    }

    private val TextLayoutResult.lines
        get() = 0 until lineCount

    private fun assertStartsAtTheEdge(drawn: TextLayoutResult) {
        assertTrue(drawn.lineCount > 1)
        val edges =
            if (layout == LayoutDirection.Ltr) drawn.lines.map(drawn::getLineLeft)
            else drawn.lines.map { drawn.size.width - drawn.getLineRight(it) }
        edges.forEach { assertEquals(0f, it, 1f) }
    }

    @Test
    fun `a title sticks to the edge where one begins to read, whatever its language`() {
        show { MaterialTheme.typography.titleMedium }
        for (layout in LayoutDirection.entries) {
            assertStartsAtTheEdge(draw("A quiet evening with the otters at the lake", layout))
            assertStartsAtTheEdge(draw("أمسية هادئة مع ثعالب الماء على البحيرة الكبيرة", layout))
        }
    }

    @Test
    fun `a command begins at the left in every language`() {
        show { MaterialTheme.typography.bodyMedium.codeBlock() }
        for (layout in LayoutDirection.entries) {
            val drawn = draw("--extract-audio --audio-format wav --no-mtime", layout)
            assertTrue(drawn.lineCount > 1)
            drawn.lines.forEach { assertEquals(0f, drawn.getLineLeft(it), 1f) }
        }
    }

    @Test
    fun `the parts of a list follow each other in the direction of the language`() {
        show { MaterialTheme.typography.bodyMedium }
        val parts = listOf("AV1", "mp4", "84 MB")

        val drawn = draw(parts.joined("، ", isMirrored = true), LayoutDirection.Rtl)
        val places = parts.map { drawn.getBoundingBox(text.indexOf(it)).left }
        assertEquals(places.sortedDescending(), places)
        // The comma stands behind the first part, seen from the right.
        val comma = drawn.getBoundingBox(text.indexOf('،'))
        assertTrue(comma.left < places[0] && comma.left > places[1])

        assertEquals("AV1, mp4, 84 MB", parts.joined(", ", isMirrored = false))
    }
}
