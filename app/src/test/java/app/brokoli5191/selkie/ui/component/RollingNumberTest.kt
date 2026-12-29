package app.brokoli5191.selkie.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-rAT")
class RollingNumberTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a counting text that does not fit goes on in the next line`() {
        compose.setContent {
            SelkieTheme(fakeSettings()) {
                RowGroup(Modifier.width(180.dp)) { row { AllRow("Alle", 100, 100, {}) } }
            }
        }

        val text = "100 von 100 ausgewählt"
        val row = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val signs = row.layoutInfo.leaves()

        compose.runOnIdle {
            val bounds = row.layoutInfo.coordinates.boundsInRoot()
            assertEquals(text.pieces().size, signs.count { it.width > 0 && it.liesIn(bounds) })
        }
    }

    /** What turns on its own, one word after the other. */
    private fun String.pieces() = words().flatMap(String::signs)

    @Test
    fun `a line can only end between two words`() {
        assertEquals(listOf("1 ", "von ", "100 ", "ausgewählt"), "1 von 100 ausgewählt".words())
    }

    @Test
    fun `only digits turn on their own`() {
        assertEquals(listOf("1", "2", ".", "4", "\u00A0MB/s"), "12.4\u00A0MB/s".signs())
        assertEquals(listOf("Noch ", "3", "3", " Sek."), "Noch 33 Sek.".signs())
    }

    @Test
    fun `digits roll up only if there is more of something`() {
        fun isGrowing(before: String, after: String, value: Pair<Long, Long>? = null) =
            Meter(before, value?.first).apply { show(after, value?.second) }.isGrowing

        assertTrue(isGrowing("9 %", "10 %"))
        assertFalse(isGrowing("2 min left", "1 min left"))
        // The unit changes as well.
        assertFalse(isGrowing("1 min left", "59 sec left", 60L to 59L))
        assertFalse(isGrowing("1 MB/s", "999 kB/s", 1_000_000L to 999_000L))
        assertTrue(isGrowing("999 MB", "1 GB", 999_000_000L to 1_000_000_000L))
    }

    private fun LayoutInfo.liesIn(bounds: Rect): Boolean {
        val own = coordinates.boundsInRoot()
        return bounds.contains(own.topLeft) && bounds.contains(own.bottomRight - Offset(1f, 1f))
    }

    /**
     * A screen reader gets the number as one text, so its signs are only found among the layouts,
     * and Compose keeps those to itself.
     */
    private fun LayoutInfo.leaves(): List<LayoutInfo> {
        val children = javaClass.methods.first { it.name.startsWith("getChildren$") }
        val found = (children.invoke(this) as List<*>).map { it as LayoutInfo }
        return if (found.isEmpty()) listOf(this) else found.flatMap { it.leaves() }
    }
}
