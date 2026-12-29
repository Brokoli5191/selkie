package app.brokoli5191.selkie.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Speeds are ways per second. */
class CurvesTest {
    private val curves =
        listOf<FiniteAnimationSpec<Float>>(
            Curves.fastSpatialSpec(),
            Curves.defaultSpatialSpec(),
            Curves.slowSpatialSpec(),
        )

    /** Where something is in each frame. */
    private fun FiniteAnimationSpec<Float>.way(
        from: Float,
        to: Float,
        speed: Float = 0f,
    ): List<Float> {
        val animation = TargetBasedAnimation(this, Float.VectorConverter, from, to, speed)
        val frames = (animation.durationNanos / FRAME_NANOS).toInt() + 2
        return List(frames) { animation.getValueFromNanos(it * FRAME_NANOS) }
    }

    @Test
    fun `nothing slides past its place, no matter how fast it comes`() {
        for (curve in curves) {
            for (speed in listOf(0f, 0.5f, 2f, 10f, 100f)) {
                val way = curve.way(from = 0f, to = 1f, speed)

                assertEquals("$speed: $way", way.sorted(), way)
                assertEquals("$speed: $way", 1f, way.last(), 0f)
            }
        }
    }

    @Test
    fun `what comes in gets slower all the way`() {
        for (curve in curves) {
            val steps = curve.way(from = 0f, to = 1f).zipWithNext { a, b -> b - a }.dropLast(1)

            assertEquals("$steps", steps.sortedDescending(), steps)
        }
    }

    @Test
    fun `what a finger has let go of goes on as fast as it was`() {
        for (speed in listOf(4f, 6f, 9f)) {
            val way = Curves.defaultSpatialSpec<Float>().way(from = 0.4f, to = 1f, speed)

            assertEquals("$way", speed / FRAMES_PER_SECOND, way[1] - way[0], 0.02f)
        }
    }

    @Test
    fun `what has to turn around brakes first and does not swing`() {
        val way = Curves.defaultSpatialSpec<Float>().way(from = 0.5f, to = 0f, speed = 3f)

        val turn = way.indexOf(way.max())
        assertTrue("$way", turn in 1..8 && way[turn] < 0.7f)
        assertEquals("$way", way.drop(turn).sortedDescending(), way.drop(turn))
        assertEquals("$way", 0f, way.last(), 0f)
        assertTrue("$way", way.size < FRAMES_PER_SECOND / 2)
    }

    @Test
    fun `sizes do not swing either`() {
        val size =
            TargetBasedAnimation(
                Curves.defaultSpatialSpec(),
                IntSize.VectorConverter,
                IntSize(100, 40),
                IntSize(300, 20),
            )

        val sizes = List(30) { size.getValueFromNanos(it * FRAME_NANOS) }

        assertEquals(sizes.map { it.width }.sorted(), sizes.map { it.width })
        assertEquals(sizes.map { it.height }.sortedDescending(), sizes.map { it.height })
        assertEquals(IntSize(300, 20), sizes.last())
    }

    private companion object {
        const val FRAMES_PER_SECOND = 60
        const val FRAME_NANOS = 1_000_000_000L / FRAMES_PER_SECOND
    }
}
