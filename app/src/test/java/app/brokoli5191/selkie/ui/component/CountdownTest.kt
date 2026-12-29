package app.brokoli5191.selkie.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

class CountdownTest {
    private val countdown = Countdown()
    private var news = 0

    private fun hear(estimate: Int?) = countdown.hear(estimate, news++)

    /** What somebody reads after each second with these [estimates]. */
    private fun read(vararg estimates: Int?): List<Int?> = estimates.map {
        hear(it)
        countdown.shown.also { countdown.tick() }
    }

    @Test
    fun `counts down although the estimate goes up and down`() {
        assertEquals(listOf(60, 59, 58, 57, 56, 55), read(60, 57, 61, 55, 58, 54))
    }

    @Test
    fun `the seconds are shorter or longer until it is right again`() {
        hear(60)
        assertEquals(1_000L, countdown.second)

        hear(57)
        assertEquals(800L, countdown.second)

        hear(63)
        assertEquals(1_250L, countdown.second)
        assertEquals(60, countdown.shown)
    }

    @Test
    fun `jumps if everything has changed`() {
        assertEquals(listOf(60, 59, 200, 199), read(60, 61, 200, 197))
        assertEquals(listOf(12, 11), read(12, 11))
    }

    @Test
    fun `stands still if nobody says anything any more`() {
        hear(30)

        repeat(5) { countdown.tick() }

        assertEquals(28, countdown.shown)
    }

    @Test
    fun `the same news twice is no news`() {
        hear(30)
        countdown.hear(90, news - 1)

        assertEquals(30, countdown.shown)
    }

    @Test
    fun `nothing is over before somebody says so`() {
        assertEquals(listOf<Int?>(2, 1, 1, 1), read(2, 1, 1, 1))

        hear(0)
        countdown.tick()

        assertEquals(0, countdown.shown)
    }

    @Test
    fun `says nothing as long as nobody knows`() {
        assertEquals(listOf(null, 40, null, 38), read(null, 40, null, 38))
    }
}
