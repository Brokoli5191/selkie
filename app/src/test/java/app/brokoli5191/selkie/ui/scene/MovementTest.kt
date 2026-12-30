package app.brokoli5191.selkie.ui.scene

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementTest {
    private val inTheMiddle = Offset(100f, 100f)

    private fun clock(seconds: Float, tappedAt: Float? = null) =
        Clock().apply {
            if (tappedAt == null) {
                goOn(seconds)
            } else {
                goOn(tappedAt)
                tap()
                goOn(seconds - tappedAt)
            }
        }

    private fun Movement.at(clock: Clock) =
        PartMove().also {
            it.reset(inTheMiddle)
            move(it, clock)
        }

    private fun Movement.at(seconds: Float) = at(clock(seconds))

    /** 25 pictures a second. The first seconds are those in which something sets out. */
    private fun Movement.between(start: Float, end: Float) =
        generateSequence(start) { it + 0.04f }.takeWhile { it <= end }.map { at(it) }.toList()

    @Test
    fun `a drawing says how something moves`() {
        val point = Offset(160f, 90.5f)
        val expected =
            mapOf(
                "bob 2.5 4s" to Movement.Bob(2.5f, Beat(4f)),
                "drift 5 6s @0.2" to Movement.Drift(5f, Beat(6f, lag = 0.2f)),
                "tilt 4 3.5s 160,90.5" to Movement.Tilt(4f, Beat(3.5f), point),
                "tilt -4 0.8s 160,90.5 @0.1 x3 7s" to
                    Movement.Tilt(-4f, Beat(0.8f, lag = 0.1f, turns = 3, every = 7f), point),
                "pulse 0.1 3s" to Movement.Pulse(0.1f, Beat(3f)),
                "stretch 0.1 3s" to Movement.Stretch(0.1f, Beat(3f)),
                "breathe 0.05 5s 160,90.5" to Movement.Breathe(0.05f, 0.05f, 5f, point),
                "breathe 0.05 0.01 5s 160,90.5" to Movement.Breathe(0.05f, 0.01f, 5f, point),
                "heave 2 5s" to Movement.Heave(2f, 5f),
                " flow -46 9s" to Movement.Flow(-46f, 9f),
                "cross -300 90 260s" to Movement.Cross(-300f, 90f, 260f),
                "fall 12 40 5s" to Movement.Fall(12f, 40f, 5f),
                "splash 160,90.5" to Movement.Splash(point),
                "blink 4.6s 160,90.5" to Movement.Blink(4.6f, point),
            )

        for ((text, movement) in expected) assertEquals(movement, Movement.of(text))
        for (mistake in listOf("tilt 4 3.5s", "bob 3", "bob 3 4s x3", "jump 3 4s")) {
            assertThrows(mistake, RuntimeException::class.java) { Movement.of(mistake) }
        }
    }

    // Those who want no animations see the picture as it was drawn.
    @Test
    fun `everything begins where it was drawn`() {
        val all =
            listOf("bob 3 4s", "drift 5 6s @0.4", "tilt 4 3s 1,2", "tilt 4 1s 1,2 @0.3 x3 7s") +
                listOf("pulse 0.1 3s @0.5", "stretch 0.1 3s", "breathe 0.05 5s 1,2") +
                listOf("heave 2 5s", "flow -46 9s", "cross -300 90 260s", "cross 300 -70 90s") +
                listOf("fall 12 40 5s", "splash 160,152", "blink 4.6s 1,2")
        for (text in all) {
            val start = Movement.of(text).at(0f)
            for (way in listOf(start.x, start.y, start.rotation)) {
                assertEquals(text, 0f, way, 0.001f)
            }
            for (size in listOf(start.scaleX, start.scaleY)) assertEquals(text, 1f, size, 0.001f)
        }
    }

    // A frame that is missing now and then is seen at once.
    @Test
    fun `pictures move evenly on every screen`() {
        for ((screen, picture) in mapOf(60 to 60, 90 to 90, 120 to 60, 144 to 72)) {
            var last = 0L
            val moves =
                (1..screen).count {
                    val now = it * 1000L / screen
                    isWorthAFrame(now - last).also { isNew -> if (isNew) last = now }
                }

            assertEquals("$screen frames in a second", picture, moves)
        }
    }

    // It would look as if somebody had pushed it otherwise.
    @Test
    fun `what swings or flows sets out slowly`() {
        for (movement in listOf(Movement.of("bob 3 4s"), Movement.of("drift 3 4s @0.2"))) {
            val first = movement.at(0.04f)
            assertEquals("$movement", 0f, first.x + first.y, 0.02f)
        }
        val flow = Movement.Flow(-46f, 9f)
        assertTrue(flow.at(0.1f).x > (flow.at(5.1f).x - flow.at(5f).x) / 4)
    }

    @Test
    fun `what swings stays within its limits`() {
        val bob = Movement.of("bob 3 4s").between(4f, 12f)
        assertEquals(3f, bob.maxOf { it.y }, 0.01f)
        assertEquals(-3f, bob.minOf { it.y }, 0.01f)
        val tilt = Movement.of("tilt 4 3s 1,2").between(4f, 12f)
        assertEquals(4f, tilt.maxOf { it.rotation }, 0.02f)
        assertEquals(Offset(1f, 2f), tilt.first().pivot)
        val pulse = Movement.of("pulse 0.1 3s").between(4f, 12f)
        assertEquals(1.1f, pulse.maxOf { it.scale }, 0.01f)
        val stretch = Movement.of("stretch 0.1 3s").between(4f, 12f)
        assertEquals(1.1f, stretch.maxOf { it.scaleX }, 0.01f)
        assertEquals(setOf(1f), stretch.map { it.scaleY }.toSet())
    }

    @Test
    fun `what hangs on something follows it`() {
        val first = Movement.of("tilt 4 2s 1,2")
        val second = Movement.of("tilt 4 2s 1,2 @0.25")

        assertEquals(first.at(6f).rotation, second.at(6.5f).rotation, 0.01f)
    }

    @Test
    fun `somebody waves three times, rests, and waves again`() {
        val wave = Movement.of("tilt 10 1s 1,2 x3 8s")

        for (start in listOf(0f, 8f, 16f)) {
            assertTrue(wave.between(start, start + 3f).maxOf { it.rotation } > 9.5f)
            assertTrue(wave.between(start + 3f, start + 7.9f).all { it.rotation == 0f })
        }
        // The first one is smaller, because it sets out gently.
        val waves = wave.between(0f, 3f).zipWithNext { a, b -> a.rotation < 3f && b.rotation >= 3f }
        assertEquals(3, waves.count { it })
        assertTrue(wave.at(clock(6.25f, tappedAt = 5f)).rotation > 9.5f)
    }

    @Test
    fun `whoever breathes in gets larger from where they lie`() {
        val breathe = Movement.of("breathe 0.1 0.02 5s 10,20")

        assertEquals(1.1f, breathe.at(2f).scaleY, 0.001f)
        assertEquals(1.02f, breathe.at(2f).scaleX, 0.001f)
        assertEquals(1f, breathe.at(4.7f).scaleY, 0f)
        assertEquals(Offset(10f, 20f), breathe.at(2f).pivot)
        assertEquals(-3f, Movement.of("heave 3 5s").at(2f).y, 0.001f)
    }

    @Test
    fun `waves go on and on without a jump`() {
        val flow = Movement.Flow(-46f, 9f)
        val ways = flow.between(2f, 40f).zipWithNext { a, b -> (b.x - a.x + 46f) % 46f }

        // The shape repeats after 46 units, so the end looks like the beginning.
        for (way in ways) assertEquals(46f - 46f * 0.04f / 9f, way, 0.01f)
    }

    @Test
    fun `a boat leaves the picture and comes back on the other side`() {
        val boat = Movement.Cross(from = 300f, to = -75f, period = 120f)
        val ways = boat.between(0f, 240f).map { it.x }

        assertTrue(ways.all { it > -75.01f && it < 300.01f })
        val jumps = ways.zipWithNext().filter { (a, b) -> b > a }
        assertEquals(2, jumps.size)
        for ((gone, back) in jumps) {
            assertEquals(-75f, gone, 0.2f)
            assertEquals(300f, back, 0.2f)
        }
        assertEquals(ways.first(), boat.at(120f + 0.75f).x, 0.01f)
    }

    @Test
    fun `a drop falls faster and faster and is gone until the next one`() {
        val drop = Movement.Fall(above = 12f, below = 40f, period = 5f)

        assertTrue(drop.at(0.2f).y > 0f)
        assertTrue(drop.at(0.3f).y - drop.at(0.2f).y > drop.at(0.2f).y - drop.at(0.1f).y)
        assertTrue(drop.between(0.5f, 4.5f).all { it.isGone })
        assertEquals(-12f, drop.at(5f - 0.2828f).y, 0.01f)
    }

    @Test
    fun `drops fly out of the water when somebody taps`() {
        val splash = Movement.Splash(Offset(130f, 154f))
        fun after(tap: Float) = splash.at(clock(9f + tap, tappedAt = 9f))

        assertTrue(splash.at(8f).isGone)
        // It comes out of the water, turns around where it was drawn, and falls back.
        assertEquals(30f, after(0f).x, 0.01f)
        assertEquals(54f, after(0f).y, 0.01f)
        assertEquals(0f, after(0.6f).x, 0.01f)
        assertEquals(0f, after(0.6f).y, 0.01f)
        assertEquals(-15f, after(0.9f).x, 0.01f)
        assertEquals(13.5f, after(0.9f).y, 0.01f)
        assertTrue(after(1.21f).isGone)
    }

    @Test
    fun `eyes are open most of the time`() {
        val blink = Movement.Blink(4.6f, Offset(1f, 2f))

        assertEquals(1f, blink.at(2.2f).scaleY, 0f)
        assertEquals(0.08f, blink.at(2.32f).scaleY, 0f)
        assertEquals(1f, blink.at(2.5f).scaleY, 0f)
        assertEquals(1f, blink.at(2.32f).scaleX, 0f)
        assertEquals(Offset(1f, 2f), blink.at(2.32f).pivot)
        val open = blink.between(0f, 60f).count { it.scaleY == 1f }
        assertTrue("$open of 1501", open in 1400..1490)
    }

    @Test
    fun `somebody who sleeps is woken up and falls asleep again`() {
        val still = HopMove(0f, 0f)
        fun Reaction.at(clock: Clock) =
            PartMove().also {
                it.reset(inTheMiddle)
                move(it, clock, still)
            }

        val before = clock(9f)
        assertTrue(Reaction.Awake.at(before).isGone)
        assertTrue(Reaction.Bang.at(before).isGone)
        assertEquals(1f, Reaction.Asleep.at(before).scale, 0f)
        assertEquals(1f, Reaction.Burst.at(before).scale, 0f)
        val woken = clock(9.2f, tappedAt = 9f)
        assertEquals(1f, Reaction.Awake.at(woken).scaleY, 0f)
        assertFalse(Reaction.Bang.at(woken).isGone)
        assertTrue(Reaction.Asleep.at(woken).isGone)
        assertTrue(Reaction.Burst.at(woken).isGone)
        val asleepAgain = clock(14f, tappedAt = 9f)
        assertTrue(Reaction.Awake.at(asleepAgain).isGone)
        assertEquals(1f, Reaction.Asleep.at(asleepAgain).scale, 0f)
        assertEquals(1f, Reaction.Burst.at(asleepAgain).scale, 0f)
    }

    // There is no bubble that could burst a second time.
    @Test
    fun `a second tap keeps somebody awake and nothing bursts again`() {
        val clock = clock(10f, tappedAt = 9f)
        clock.tap()
        clock.goOn(0.1f)

        assertEquals(0.1f, clock.sinceTap, 0.001f)
        assertEquals(1.1f, clock.sinceWaking, 0.001f)
    }

    @Test
    fun `a jump stretches and gets back to where it was`() {
        fun hop(height: Float, pace: Float) =
            PartMove().also {
                it.reset(inTheMiddle)
                Reaction.Hop.move(it, clock(1f), HopMove(height, pace))
            }

        assertEquals(-8f, hop(8f, 0f).y, 0f)
        assertEquals(1f, hop(8f, 0f).scale, 0f)
        assertTrue(hop(0f, 1f).scaleY > 1f && hop(0f, 1f).scaleX < 1f)
        assertEquals(0f, hop(0f, 0f).y, 0f)
    }
}
