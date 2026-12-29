package app.brokoli5191.selkie.ui.scene

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MovementTest {
    private fun Movement.at(seconds: Float) =
        PartMove().also {
            it.reset(Offset.Zero)
            move(it, seconds)
        }

    private fun Movement.over(seconds: Float) = (0..100).map { at(seconds * it / 100) }

    @Test
    fun `a drawing says how something moves`() {
        assertEquals(Movement.Bob(2.5f, 4f), Movement.of("bob 2.5 4s"))
        assertEquals(Movement.Drift(5f, 6f), Movement.of("drift 5 6s"))
        assertEquals(Movement.Tilt(4f, 3.5f, Offset(160f, 90f)), Movement.of("tilt 4 3.5s 160,90"))
        assertEquals(Movement.Flow(-46f, 9f), Movement.of(" flow -46 9s"))
        assertEquals(
            Movement.Blink(4.6f, Offset(196f, 104.5f)),
            Movement.of("blink 4.6s 196,104.5"),
        )
        assertEquals(Movement.Pulse(0.1f, 3f), Movement.of("pulse 0.1 3s"))
        assertThrows(IllegalArgumentException::class.java) { Movement.of("tilt 4 3.5s") }
    }

    // Those who want no animations see the picture as it was drawn.
    @Test
    fun `everything begins where it was drawn`() {
        val all =
            listOf("bob 3 4s", "drift 5 6s", "tilt 4 3s 1,2", "flow -46 9s", "blink 4.6s 1,2") +
                "pulse 0.1 3s"
        for (text in all) {
            val start = Movement.of(text).at(0f)
            for (way in listOf(start.x, start.y, start.rotation)) assertEquals(
                text,
                0f,
                way,
                0.001f,
            )
            for (size in listOf(start.scaleX, start.scaleY)) assertEquals(text, 1f, size, 0.001f)
        }
    }

    @Test
    fun `waves go on and on without a jump`() {
        val flow = Movement.Flow(-46f, 9f)

        assertEquals(-23f, flow.at(4.5f).x, 0.01f)
        // The shape repeats after 46 units, so this looks like the beginning.
        assertEquals(-46f, flow.at(8.999f).x, 0.01f)
        assertEquals(0f, flow.at(9f).x, 0.01f)
        assertEquals(-23f, flow.at(904.5f).x, 0.1f)
    }

    @Test
    fun `what swings stays within its limits`() {
        assertEquals(3f, Movement.Bob(3f, 4f).over(4f).maxOf { it.y }, 0.01f)
        assertEquals(-3f, Movement.Bob(3f, 4f).over(4f).minOf { it.y }, 0.01f)
        assertEquals(4f, Movement.Tilt(4f, 3f, Offset.Zero).over(3f).maxOf { it.rotation }, 0.01f)
        assertEquals(1.1f, Movement.Pulse(0.1f, 3f).over(3f).maxOf { it.scale }, 0.01f)
    }

    @Test
    fun `eyes are open most of the time`() {
        val blink = Movement.Blink(4.6f, Offset(1f, 2f))

        assertEquals(1f, blink.at(2.1f).scaleY, 0f)
        assertEquals(0.08f, blink.at(2.3f).scaleY, 0f)
        assertEquals(1f, blink.at(2.5f).scaleY, 0f)
        assertEquals(1f, blink.at(2.3f).scaleX, 0f)
        assertEquals(Offset(1f, 2f), blink.at(2.3f).pivot)
    }
}
