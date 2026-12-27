package app.brokoli5191.selkie.ui.theme

import android.graphics.Rect
import android.graphics.Region
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShapesTest {
    private val size = Size(200f, 100f)
    private val round = SelkieShape(all = CornerSize(40.dp))
    private val dogEar = SelkieShape(all = CornerSize(40.dp), dogEar = CornerSize(40.dp))

    @Test
    fun `the dog-ear cuts the upper corner at the end`() {
        assertTrue(round.contains(185, 15))
        assertFalse(dogEar.contains(185, 15))
        assertTrue(dogEar.contains(175, 20))
        // The other corners stay round.
        assertTrue(dogEar.contains(15, 15))
        assertTrue(dogEar.contains(15, 85))
        assertTrue(dogEar.contains(185, 85))
        assertFalse(dogEar.contains(5, 5))
    }

    @Test
    fun `the dog-ear is on the other side for right to left`() {
        assertFalse(dogEar.contains(15, 15, LayoutDirection.Rtl))
        assertTrue(dogEar.contains(185, 15, LayoutDirection.Rtl))
    }

    @Test
    fun `a shape changes step by step into another one`() {
        val start = dogEar.lerp(round, 0f) as Shape
        val end = dogEar.lerp(round, 1f) as Shape

        assertFalse(start.contains(185, 15))
        assertTrue(end.contains(185, 15))
        // The point lies between the cut and the curve, so it comes in on the way.
        val steps = (0..10).map { (dogEar.lerp(round, it / 10f) as Shape).contains(183, 17) }
        assertEquals(steps.sorted(), steps)
        assertTrue(true in steps && false in steps)
    }

    @Test
    fun `a spring may swing too far`() {
        val shapes: List<CornerBasedShape> =
            listOf(round, dogEar, SelkieShape(all = CornerSize(0.dp)), RoundedCornerShape(50))
        for (from in shapes.filterIsInstance<SelkieShape>()) {
            for (to in shapes) {
                for (t in listOf(-0.6f, -0.1f, 0.3f, 1.2f, 1.7f)) {
                    val between = from.lerp(to, t) as Shape
                    val bounds = Rect().also { between.region().getBounds(it) }
                    assertTrue("$from to $to at $t: $bounds", Rect(0, 0, 200, 100).contains(bounds))
                    assertTrue(between.contains(100, 50))
                }
            }
        }
    }

    @Test
    fun `other kinds of shapes are left to Compose`() {
        assertNotNull(round.lerp(RoundedCornerShape(8.dp), 0.5f))
        assertNull(round.lerp(null, 0.5f))
        assertNull(round.lerp("circle", 0.5f))
    }

    @Test
    fun `rows have large corners only at the ends of their group`() {
        fun corners(index: Int, count: Int) =
            (SelkieShapes.row(index, count).shape as CornerBasedShape).run {
                listOf(topStart, topEnd, bottomEnd, bottomStart).map { it.toPx(size, Density(1f)) }
            }

        assertEquals(listOf(28f, 28f, 28f, 28f), corners(0, 1))
        assertEquals(listOf(28f, 28f, 4f, 4f), corners(0, 3))
        assertEquals(listOf(4f, 4f, 4f, 4f), corners(1, 3))
        assertEquals(listOf(4f, 4f, 28f, 28f), corners(2, 3))
    }

    @Test
    fun `the same place always has the same shapes`() {
        assertSame(SelkieShapes.row(1, 3), SelkieShapes.row(2, 5))
        assertSame(SelkieShapes.connected(0, 3), SelkieShapes.connected(0, 4))
        assertSame(SelkieShapes.stacked(0, 3, true), SelkieShapes.stacked(0, 4, true))
    }

    private fun Shape.contains(
        x: Int,
        y: Int,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ): Boolean = region(direction).contains(x, y)

    private fun Shape.region(direction: LayoutDirection = LayoutDirection.Ltr): Region {
        val outline: Outline = createOutline(size, direction, Density(1f))
        val path = Path().apply { addOutline(outline) }
        return Region().apply {
            setPath(path.asAndroidPath(), Region(-100, -100, 300, 200))
        }
    }
}
