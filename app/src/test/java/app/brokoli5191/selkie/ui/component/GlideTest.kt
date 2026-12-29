package app.brokoli5191.selkie.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlideTest {
    private val glide = Glide(0f)

    /** Says from one frame to the next where the goal is, and hears where the seal is then. */
    private fun swim(millis: Int, goal: (time: Long) -> Float): List<Float> =
        (0L..millis step FRAME).map { glide.move(it, goal(it)) }

    private fun List<Float>.steps() = zipWithNext { a, b -> b - a }

    @Test
    fun `moves in every frame although there is news only once a second`() {
        val way = swim(20_000) { time -> (time / 1_000 + 1) * 0.04f }

        val steps = way.steps().drop(1)
        assertTrue("${steps.min()}", steps.min() > 0f)
        // Once it knows how often it hears something, it neither hurries nor waits.
        val later = steps.drop(steps.size / 2)
        assertTrue("${later.min()} to ${later.max()}", later.max() < later.min() * 2)
    }

    @Test
    fun `does not stand still if the news is late now and then`() {
        val times =
            generateSequence(0L to 0) { (time, number) ->
                time + listOf(900L, 1_200L, 1_050L)[number % 3] to number + 1
            }
        val news = times.takeWhile { it.first < 20_000 }.toList()

        val way = swim(20_000) { time -> news.last { it.first <= time }.second * 0.04f + 0.04f }

        assertTrue(way.steps().drop(1).min() > 0f)
    }

    @Test
    fun `is not far behind`() {
        val way = swim(20_000) { time -> (time / 1_000 + 1) * 0.04f }

        val behind = way.indices.map { (it * FRAME / 1_000 + 1) * 0.04f - way[it] }
        assertTrue("${behind.max()}", behind.max() < 0.1f)
    }

    @Test
    fun `news in every frame does not keep it from moving`() {
        val way = swim(2_000) { time -> time / 2_000f }

        assertTrue("${way.last()}", way.last() > 0.9f)
    }

    @Test
    fun `swims back where something begins anew`() {
        swim(1_000) { 0.8f }
        val there = glide.move(1_500, 0.8f)

        val back = (1_510L..2_200L step FRAME).map { glide.move(it, 0.05f) }

        assertEquals(0.8f, there, 0f)
        assertEquals(back.sortedDescending(), back)
        assertEquals(0.05f, back.last(), 0f)
        // It neither starts nor ends with a jerk.
        val steps = back.steps().map { -it }
        assertTrue("$steps", steps.first() < steps.max() / 3)
    }

    @Test
    fun `rests at the end`() {
        swim(1_600) { 1f }

        assertTrue(glide.isAtRest)
        assertEquals(1f, glide.goal, 0f)
    }

    private companion object {
        /** In milliseconds, a bit less than on most phones. */
        const val FRAME = 16L
    }
}
