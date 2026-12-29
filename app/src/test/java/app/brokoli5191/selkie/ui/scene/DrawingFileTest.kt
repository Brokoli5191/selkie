package app.brokoli5191.selkie.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DrawingFileTest {
    private fun read(content: String): Drawing =
        readDrawing(
            """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180">$content</svg>"""
                .byteInputStream(),
        )

    private fun shape(text: String) = read(text).nodes.single() as Drawing.Shape

    private fun part(text: String) = read(text).nodes.single() as Drawing.Part

    private fun assertBounds(expected: Rect, shape: Drawing.Shape) {
        val bounds = shape.path.getBounds()
        assertEquals(expected.left, bounds.left, 0.01f)
        assertEquals(expected.top, bounds.top, 0.01f)
        assertEquals(expected.right, bounds.right, 0.01f)
        assertEquals(expected.bottom, bounds.bottom, 0.01f)
    }

    @Test
    fun `every shape knows what it is`() {
        val drawing =
            read(
                """
                <!-- The sea -->
                <rect class="waterDeep" x="0" y="90" width="320" height="90"/>
                <circle class="disc" cx="60" cy="40" r="20"/>
                <ellipse class="fur" cx="160" cy="100" rx="30" ry="10"/>
                <path class="ink" d="M10 10H30V20H10Z"/>
                """,
            )

        assertEquals(Size(320f, 180f), drawing.size)
        val shapes = drawing.nodes.map { it as Drawing.Shape }
        assertEquals(listOf(Role.WaterDeep, Role.Disc, Role.Fur, Role.Ink), shapes.map { it.role })
        assertBounds(Rect(0f, 90f, 320f, 180f), shapes[0])
        assertBounds(Rect(40f, 20f, 80f, 60f), shapes[1])
        assertBounds(Rect(130f, 90f, 190f, 110f), shapes[2])
        assertBounds(Rect(10f, 10f, 30f, 20f), shapes[3])
        assertEquals(List(4) { null }, shapes.map { it.stroke })
    }

    @Test
    fun `lines have round ends and grow with their group`() {
        val line =
            shape(
                """<g transform="translate(10 20) scale(2)">
                <path class="line-accent" stroke-width="3" stroke-linecap="round" d="M0 0H10"/></g>""",
            )

        assertEquals(Role.Accent, line.role)
        assertEquals(6f, line.stroke!!.width, 0.01f)
        assertEquals(StrokeCap.Round, line.stroke.cap)
        assertBounds(Rect(10f, 20f, 30f, 20f), line)
    }

    // The last one comes first, as every browser does it.
    @Test
    fun `a group can be moved, turned and made larger`() {
        val turned =
            shape(
                """<g transform="translate(100 0) rotate(90)">
                <rect class="wood" x="0" y="0" width="20" height="10"/></g>""",
            )
        assertBounds(Rect(90f, 0f, 100f, 20f), turned)

        val aroundPoint =
            shape(
                """<g transform="rotate(180 50 50)">
                <rect class="wood" x="0" y="0" width="20" height="10"/></g>""",
            )
        assertBounds(Rect(80f, 90f, 100f, 100f), aroundPoint)

        val inside =
            shape(
                """<g transform="translate(5,5)"><g transform="scale(2 3)">
                <rect class="wood" x="1" y="1" width="1" height="1"/></g></g>""",
            )
        assertBounds(Rect(7f, 8f, 9f, 11f), inside)
    }

    @Test
    fun `groups that move are parts that the app can find`() {
        val drawing =
            read(
                """
                <g><circle class="far" cx="1" cy="1" r="1"/></g>
                <g id="seal" data-motion="bob 3 4s;tilt 1.2 7s 196,152" data-tap="hop">
                    <g id="eyes" data-motion="blink 4.6s 196,104">
                        <circle class="ink" cx="100" cy="100" r="5"/>
                    </g>
                    <circle class="fur" cx="110" cy="100" r="5"/>
                </g>
                <g id="stars" data-time="night"><circle class="disc" cx="9" cy="9" r="1"/></g>
                """,
            )

        assertEquals(setOf("seal", "eyes", "stars"), drawing.parts)
        assertEquals(Role.Far, (drawing.nodes[0] as Drawing.Shape).role)
        val seal = drawing.nodes[1] as Drawing.Part
        assertEquals(Reaction.Hop, seal.reaction)
        assertEquals(Offset(105f, 100f), seal.center)
        assertEquals(
            listOf(
                Movement.Bob(3f, Beat(4f)),
                Movement.Tilt(1.2f, Beat(7f), Offset(196f, 152f)),
            ),
            seal.movements,
        )
        assertNull(seal.time)
        assertNull((seal.nodes[0] as Drawing.Part).reaction)
        assertEquals(TimeOfDay.Night, (drawing.nodes[2] as Drawing.Part).time)
    }

    @Test
    fun `a group without a name can move as well`() {
        val part =
            part("""<g data-motion="drift 5 6s"><circle class="far" cx="1" cy="1" r="1"/></g>""")

        assertNull(part.id)
        assertEquals(listOf(Movement.Drift(5f, Beat(6f))), part.movements)
    }

    @Test
    fun `mistakes in a file are not passed over`() {
        val mistakes =
            listOf(
                """<text class="ink">Hello</text>""",
                """<circle class="blue" cx="1" cy="1" r="1"/>""",
                """<circle cx="1" cy="1" r="1"/>""",
                """<circle class="ink" cx="1" cy="1"/>""",
                """<g transform="skewX(3)"><circle class="ink" cx="1" cy="1" r="1"/></g>""",
                """<g data-time="noon"><circle class="ink" cx="1" cy="1" r="1"/></g>""",
                """<g data-tap="sing"><circle class="ink" cx="1" cy="1" r="1"/></g>""",
                """<g data-motion="jump 3 4s"><circle class="ink" cx="1" cy="1" r="1"/></g>""",
            )

        for (mistake in mistakes) {
            assertThrows(mistake, RuntimeException::class.java) { read(mistake) }
        }
    }
}
