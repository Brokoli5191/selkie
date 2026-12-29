package app.brokoli5191.selkie.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-rAT")
class DividingTextTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a word that does not fit is divided between two syllables`() {
        assertEquals(listOf("Verbindungs", "problem"), lines("Verbindungsproblem", 100.dp))
    }

    @Test
    fun `nothing is divided only to fill a line`() {
        val text = "Android könnte lange Downloads abbrechen"

        assertEquals(text.split(" "), lines(text, 90.dp).flatMap { it.split(" ") })
    }

    @Test
    fun `an address gets no hyphen that would look like a part of it`() {
        val address = "example.org/Verbindungsprobleme"

        assertEquals(address, lines(address, 110.dp, isDivided = false).joinToString(""))
    }

    private fun lines(text: String, width: Dp, isDivided: Boolean = true): List<String> {
        compose.setContent { Box(Modifier.width(width)) { DividingText(text) } }
        val results = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText(text).fetchSemanticsNode()
        compose.runOnIdle {
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        }
        val layout = results.single()
        return List(layout.lineCount) {
            text.substring(layout.getLineStart(it), layout.getLineEnd(it)).trim()
        }
    }
}
