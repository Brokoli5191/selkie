package app.brokoli5191.selkie.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import app.brokoli5191.selkie.color.withContrast
import app.brokoli5191.selkie.color.withPureBlack
import app.brokoli5191.selkie.settings.ColorStyle
import app.brokoli5191.selkie.settings.SeedColor
import io.material.hct.Hct
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorsTest {
    private class Look(val name: String, val colors: ColorScheme)

    private fun looks(contrast: Float): List<Look> =
        SeedColor.entries.flatMap { seed ->
            ColorStyle.entries.flatMap { style ->
                val light = selkieColors(isDark = false, seed, style).withContrast(contrast, false)
                val dark = selkieColors(isDark = true, seed, style).withContrast(contrast, true)
                listOf(
                    Look("$seed $style light", light),
                    Look("$seed $style dark", dark),
                    Look("$seed $style black", dark.withPureBlack()),
                )
            }
        }

    /** Every pair of a text and the surface behind it that the components use. */
    private fun ColorScheme.pairs(): Map<String, Pair<Color, Color>> {
        val surfaces = mapOf("screen" to screen, "card" to card, "sheet" to sheet, "inset" to inset)
        return surfaces
            .flatMap { (name, surface) ->
                listOf(
                    "text on $name" to (onSurface to surface),
                    "quiet text on $name" to (onSurfaceVariant to surface),
                )
            }
            .toMap() +
            mapOf(
                "row that is off" to (off to card),
                "link on card" to (primary to card),
                "link on sheet" to (primary to sheet),
                "error on card" to (error to card),
                "error on sheet" to (error to sheet),
                "main button" to (onPrimary to primary),
                "chosen button" to (onSecondary to secondary),
                "chosen row" to (onSecondaryContainer to secondaryContainer),
                "short message" to (inverseOnSurface to inverseSurface),
                "sign on a white picture" to (onVeil to veil.compositeOver(Color.White)),
                "problem" to (onErrorContainer to errorContainer),
                "button of a problem" to (onError to error),
            )
    }

    @Test fun `every text can be read in every color`() = looks(contrast = 0f).check(atLeast = 4.5)

    @Test
    fun `high contrast makes every text easy to read`() = looks(contrast = 1f).check(atLeast = 7.0)

    private fun List<Look>.check(atLeast: Double) {
        val tooWeak = flatMap { look ->
            look.colors
                .pairs()
                .filterValues { (text, surface) -> contrast(text, surface) < atLeast }
                .map { (name, pair) -> "${look.name}: $name ${contrast(pair.first, pair.second)}" }
        }
        assertTrue(tooWeak.joinToString("\n"), tooWeak.isEmpty())
    }

    @Test
    fun `the other colors of a vivid theme are close to the first one`() {
        val distances =
            SeedColor.entries.associateWith { seed ->
                val colors = selkieColors(isDark = false, seed, ColorStyle.Vivid)
                val hue = hueOf(colors.primary)
                listOf(colors.secondary, colors.tertiary).map { other ->
                    (hueOf(other) - hue).mod(360.0).let { minOf(it, 360 - it) }.roundToInt()
                }
            }
        assertEquals(
            emptyMap<SeedColor, List<Int>>(),
            distances.filterValues { (second, third) -> second > 25 || third > 45 },
        )
    }

    private fun hueOf(color: Color): Double = Hct.fromInt(color.toArgb()).hue

    @Test
    fun `pure black is black, and cards still stand out from it`() {
        val colors = selkieColors(isDark = true).withPureBlack()

        assertEquals(Color.Black, colors.screen)
        val steps = listOf(colors.screen, colors.card, colors.inset).map { it.luminance() }
        assertEquals(steps.sorted().distinct(), steps)
    }

    private fun contrast(a: Color, b: Color): Double {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05) / (dark + 0.05)
    }
}
