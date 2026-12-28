package app.brokoli5191.selkie.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TitlePathTest {
    private val path = TitlePath(aside = 32f, up = 62f, size = 0.6f, length = 76f)
    private val steps = (0..76).map { it.toFloat() }

    @Test
    fun `it begins at the large place and ends in the bar`() {
        assertEquals(0f, path.upAt(0f), 0f)
        assertEquals(0f, path.asideAt(0f), 0f)
        assertEquals(1f, path.sizeAt(0f), 0f)
        assertEquals(62f, path.upAt(76f), 0.001f)
        assertEquals(32f, path.asideAt(76f), 0.001f)
        assertEquals(0.6f, path.sizeAt(76f), 0.001f)
    }

    @Test
    fun `at first the title keeps its distance to the rows below`() {
        // Two times 62 less 76: from there on it can slow down evenly.
        steps.takeWhile { it <= 48f }.forEach { assertEquals(it, path.upAt(it), 0f) }
    }

    @Test
    fun `it never jumps, never turns back and slows down at the end`() {
        val speeds = steps.zipWithNext { a, b -> path.upAt(b) - path.upAt(a) }

        assertTrue("$speeds", speeds.all { it in 0f..1.001f })
        assertTrue("$speeds", speeds.zipWithNext().all { (a, b) -> b <= a + 0.001f })
        assertTrue("$speeds", speeds.last() < 0.1f)
    }

    @Test
    fun `a title that stands in the bar already only changes its size`() {
        val inBar = TitlePath(aside = 0f, up = 0f, size = 0.6f, length = 24f)

        (0..24).forEach { assertEquals(0f, inBar.upAt(it.toFloat()), 0f) }
        assertEquals(0.7f, inBar.sizeAt(12f), 0.001f)
    }

    @Test
    fun `a title with several lines takes longer than its first line has to go`() {
        val long = TitlePath(aside = 32f, up = 62f, size = 0.6f, length = 140f)
        val places = (0..140).map { long.upAt(it.toFloat()) }

        assertEquals(places.sorted(), places)
        assertEquals(62f, places.last(), 0.001f)
    }
}
