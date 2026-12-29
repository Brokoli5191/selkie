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
    private val sharp = SelkieShape(all = CornerSize(0.dp))

    @Test
    fun `no corner is cut off or sharp`() {
        val shapes =
            with(SelkieShapes) {
                val buttons =
                    listOf(MainAction, ButtonInCard) +
                        listOf(Pair, PairInCard).flatMap {
                            listOf(it.start, it.end, it.top, it.bottom)
                        }
                val rows = (0..2).map { row(it, 3) }
                val choices =
                    (0..2).flatMap { index ->
                        listOf(Choice, ChoiceInCard).flatMap {
                            listOf(it.sideBySide(index, 3), it.stacked(index, 3))
                        }
                    }
                buttons.flatMap { listOf(it.shape, it.pressedShape) } +
                    MoreActions.run { listOfNotNull(shape, pressedShape, checkedShape) } +
                    rows.flatMap { listOf(it.shape, it.pressedShape, it.selectedShape) } +
                    choices.flatMap { listOf(it.shape, it.pressedShape, it.checkedShape) }
            }

        for (shape in shapes) {
            for (direction in LayoutDirection.entries) {
                val outline = shape.createOutline(size, direction, Density(1f))
                val corners =
                    (outline as Outline.Rounded).roundRect.run {
                        listOf(
                            topLeftCornerRadius,
                            topRightCornerRadius,
                            bottomRightCornerRadius,
                            bottomLeftCornerRadius,
                        )
                    }
                assertTrue("$shape: $corners", corners.all { it.x == it.y && it.x >= 12f })
            }
        }
    }

    @Test
    fun `the end is on the other side for right to left`() {
        val shape = SelkieShape(start = CornerSize(0.dp), end = CornerSize(40.dp))

        assertTrue(shape.contains(2, 2))
        assertFalse(shape.contains(197, 2))
        assertFalse(shape.contains(2, 2, LayoutDirection.Rtl))
        assertTrue(shape.contains(197, 2, LayoutDirection.Rtl))
    }

    @Test
    fun `a shape changes step by step into another one`() {
        val radii = (0..4).map { (sharp.lerp(round, it / 4f) as SelkieShape).radius(200f, 100f) }

        assertEquals(listOf(0f, 10f, 20f, 30f, 40f), radii)
    }

    @Test
    fun `a spring may swing too far`() {
        val shapes: List<CornerBasedShape> = listOf(round, sharp, RoundedCornerShape(50))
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
    fun `rows are rounder at the ends of their group`() {
        fun corners(index: Int, count: Int) =
            (SelkieShapes.row(index, count).shape as CornerBasedShape).run {
                listOf(topStart, topEnd, bottomEnd, bottomStart).map { it.toPx(size, Density(1f)) }
            }

        assertEquals(listOf(28f, 28f, 28f, 28f), corners(0, 1))
        assertEquals(listOf(28f, 28f, 20f, 20f), corners(0, 3))
        assertEquals(listOf(20f, 20f, 20f, 20f), corners(1, 3))
        assertEquals(listOf(20f, 20f, 28f, 28f), corners(2, 3))
    }

    @Test
    fun `large pictures are rounder than small ones`() {
        assertEquals(12f, SelkieShapes.Media.radius(72f, 40f), 0.1f)
        assertEquals(26f, SelkieShapes.Media.radius(328f, 184f), 0.5f)
        assertEquals(28f, SelkieShapes.Media.radius(1200f, 800f), 0.1f)
    }

    @Test
    fun `what lies in something round is less round by the space between them`() {
        assertEquals(14f, SelkieShapes.Card.within(14.dp).radius(104f, 58f), 0f)
        assertEquals(20f, SelkieShapes.InCard.radius(312f, 48f), 0f)
        // Half of 64 dp, and half of the 48 dp that are left inside of it.
        val pill = SelkieShape(all = CornerSize(50))
        assertEquals(32f, pill.radius(200f, 64f), 0f)
        assertEquals(24f, pill.within(8.dp).radius(184f, 48f), 0f)
        assertEquals(0f, SelkieShapes.Card.within(40.dp).radius(200f, 100f), 0f)
    }

    @Test
    fun `buttons that fill a card follow its corners, however high they are`() {
        val shapes = SelkieShapes.ChoiceInCard.sideBySide(0, 2)

        for (height in listOf(48f, 90f)) {
            assertEquals(
                20f,
                (shapes.shape as CornerBasedShape).radius(150f, height, isEnd = false),
                0f,
            )
            assertEquals(20f, (shapes.checkedShape as CornerBasedShape).radius(150f, height), 0f)
        }
    }

    @Test
    fun `the same place always has the same shapes`() {
        val choice = SelkieShapes.Choice

        assertSame(SelkieShapes.row(1, 3), SelkieShapes.row(2, 5))
        assertSame(choice.sideBySide(0, 3), choice.sideBySide(0, 4))
        assertSame(choice.stacked(0, 3), choice.stacked(0, 4))
    }

    private fun CornerBasedShape.radius(
        width: Float,
        height: Float,
        isEnd: Boolean = true,
    ): Float {
        val outline = createOutline(Size(width, height), LayoutDirection.Ltr, Density(1f))
        val rect = (outline as Outline.Rounded).roundRect
        return (if (isEnd) rect.topRightCornerRadius else rect.topLeftCornerRadius).x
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
