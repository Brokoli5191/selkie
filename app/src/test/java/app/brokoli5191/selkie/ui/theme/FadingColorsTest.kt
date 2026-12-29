package app.brokoli5191.selkie.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.RowGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FadingColorsTest {
    @get:Rule val compose = createComposeRule()

    private val light = selkieColors(isDark = false)
    private val dark = selkieColors(isDark = true)
    private var wanted by mutableStateOf(light)

    private fun show(motion: Motion) {
        compose.setContent {
            FadingColors(wanted, motion) { colors, _ ->
                Box(Modifier.fillMaxSize().background(colors.screen))
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun color(): Color = compose.onRoot().captureToImage().toPixelMap(0, 0, 8, 8)[4, 4]

    private fun colorsOverTime(): List<Color> =
        List(60) {
            compose.mainClock.advanceTimeByFrame()
            color()
        }

    @Test
    fun `the old colors fade into the new ones`() {
        show(Motion.Full)
        assertEquals(light.screen, color())

        wanted = dark
        val seen = colorsOverTime()

        assertEquals(light.screen, seen.first())
        assertEquals(dark.screen, seen.last())
        val brightness = seen.map(Color::luminance)
        assertEquals(brightness.sortedDescending(), brightness)
        val between = seen.distinct() - setOf(light.screen, dark.screen)
        assertTrue("Only ${between.size} colors between them", between.size > 5)
    }

    /** Halfway from light to dark, the page is as gray as the letters would be. */
    @Test
    fun `letters can be read almost all the time`() {
        val pairs =
            listOf<(ColorScheme) -> Pair<Color, Color>>(
                { it.onSurface to it.screen },
                { it.onSurfaceVariant to it.card },
                { it.onPrimary to it.primary },
                { it.onSecondaryContainer to it.secondaryContainer },
            )
        var shown = light
        compose.setContent { FadingColors(wanted, Motion.Full) { colors, _ -> shown = colors } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        for (next in listOf(dark, light)) {
            wanted = next
            val seen =
                List(30) {
                    compose.mainClock.advanceTimeByFrame()
                    compose.runOnIdle { shown }
                }

            for (pair in pairs) {
                val contrasts = seen.map { pair(it).contrast() }
                val unreadable = contrasts.count { it < 2 }
                assertTrue("$unreadable frames: $contrasts", unreadable <= 2)
            }
            assertEquals(next, seen.last())
        }
    }

    /** As the guidelines for accessible websites count it, from 1 to 21. */
    private fun Pair<Color, Color>.contrast(): Float {
        val (one, other) = first.luminance() to second.luminance()
        return (maxOf(one, other) + 0.05f) / (minOf(one, other) + 0.05f)
    }

    @Test
    fun `without animations the colors change at once`() {
        show(Motion.None)

        wanted = dark

        assertEquals(setOf(light.screen, dark.screen), colorsOverTime().toSet() + light.screen)
        assertEquals(dark.screen, color())
    }

    /** Material lets them fade by themselves, and then they would come in much later. */
    @Test
    fun `rows change together with what is around them`() {
        compose.setContent {
            FadingColors(wanted, Motion.Full) { colors, scheme ->
                SelkieTheme(colors, motionScheme = scheme) {
                    Column {
                        Box(Modifier.size(100.dp).background(colors.inset))
                        RowGroup { row { ActionRow("Language", onClick = {}) } }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        wanted = dark
        val seen =
            List(60) {
                compose.mainClock.advanceTimeByFrame()
                val picture = compose.onRoot().captureToImage().toPixelMap()
                val row = compose.onNodeWithText("Language").fetchSemanticsNode().boundsInRoot
                picture[8, 8] to picture[row.center.x.toInt(), row.bottom.toInt() - 8]
            }

        assertEquals(seen.map { it.first }, seen.map { it.second })
        assertEquals(dark.inset, seen.last().second)
    }

    @Test
    fun `somebody who tries one color after the other ends up with the last one`() {
        show(Motion.Full)

        for (next in listOf(dark, light, dark, light, dark)) {
            wanted = next
            repeat(5) { compose.mainClock.advanceTimeByFrame() }
        }

        assertEquals(dark.screen, colorsOverTime().last())
    }
}
