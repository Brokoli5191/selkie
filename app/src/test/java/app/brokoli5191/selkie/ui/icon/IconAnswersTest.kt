package app.brokoli5191.selkie.ui.icon

import android.content.Context
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.R
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconAnswersTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** All that are Material Symbols, by their names. */
    private val icons: Map<String, Int> =
        R.drawable::class
            .java
            .fields
            .filter { it.name.startsWith("ic_") }
            .filterNot { it.name.startsWith("ic_launcher") || it.name == "ic_stat_selkie" }
            .associate { it.name to it.getInt(null) }

    @Test
    fun `every icon has a movement of its own`() {
        assertEquals(emptyList<String>(), icons.filterValues { !hasAnswer(it) }.keys.toList())
    }

    // It would jump as soon as the movement ends.
    @Test
    fun `every icon ends as it was before`() {
        val jumps = icons.mapValues { (_, icon) ->
            val still = picture(icon, Still, at = 0f)
            listOf(answerOf(icon), arrivalOf(icon)).maxOf { answer ->
                difference(still, picture(icon, answer, at = answer.seconds))
            }
        }
        assertEquals(emptyMap<String, Float>(), jumps.filterValues { it > 0.04f })
    }

    // Whoever taps it sees it already.
    @Test
    fun `every icon starts as it was before`() {
        val jumps = icons.mapValues { (_, icon) ->
            difference(picture(icon, Still, at = 0f), picture(icon, answerOf(icon), at = 0f))
        }
        assertEquals(emptyMap<String, Float>(), jumps.filterValues { it > 0.04f })
    }

    @Test
    fun `every icon moves in between`() {
        val moves = icons.mapValues { (_, icon) ->
            val answer = answerOf(icon)
            val still = picture(icon, Still, at = 0f)
            (0..20).maxOf { difference(still, picture(icon, answer, answer.seconds * it / 20)) }
        }
        assertEquals(emptyMap<String, Float>(), moves.filterValues { it < 0.03f })
    }

    @Test
    fun `the land on the globe is somewhere else after half of the time`() {
        val still = picture(R.drawable.ic_public, Globe, at = 0f)
        val later = picture(R.drawable.ic_public, Globe, at = Globe.seconds / 2)

        assertTrue(difference(still, later) > 0.2f)
        // The circle around it does not move at all.
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
                val distance = kotlin.math.hypot(x + 0.5f - SIZE / 2, y + 0.5f - SIZE / 2) / SIZE
                if (distance in 0.35f..0.41f) {
                    assertEquals(1f, later[y * SIZE + x], 0.01f)
                }
            }
        }
    }

    @Test
    fun `a contour can be cut at two heights`() {
        val square = floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f, 0f, 100f)

        val part = square.between(20f, 70f).toList().chunked(2)

        assertEquals(
            setOf(listOf(0f, 20f), listOf(100f, 20f), listOf(100f, 70f), listOf(0f, 70f)),
            part.toSet(),
        )
        assertEquals(square.toList().chunked(2), square.between(-5f, 200f).toList().chunked(2))
    }

    /** How much of an icon has changed. */
    private fun difference(one: List<Float>, other: List<Float>): Float =
        one.zip(other) { a, b -> abs(a - b) }.sum() / one.sum()

    /** How dark each pixel is, line by line. */
    private fun picture(icon: Int, answer: IconAnswer, at: Float): List<Float> {
        val bitmap = ImageBitmap(SIZE, SIZE)
        val before = answer.before?.let { IconContours.of(it, context) }
        val stage = IconStage(IconContours.of(icon, context), before)
        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap),
            size = Size(SIZE.toFloat(), SIZE.toFloat()),
        ) {
            stage.show(answer, on = this, time = at, room = 0f, color = Color.Black)
        }
        val pixels = bitmap.toPixelMap()
        return List(SIZE * SIZE) { pixels[it % SIZE, it / SIZE].alpha }
    }

    private companion object {
        const val SIZE = 72
        val Still = IconAnswer(1f) { drawAll() }
    }
}
