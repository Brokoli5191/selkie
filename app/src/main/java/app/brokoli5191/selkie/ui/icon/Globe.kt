package app.brokoli5191.selkie.ui.icon

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The land goes around like on a globe, and the circle stays where it is. The other side of the
 * earth looks the same, so half a turn is enough to see everything come and go once.
 */
internal val Globe =
    IconAnswer(1f) {
        val turn = 180f * share(0f, 0.95f)
        outside(sea(turn)) { outside(sea(turn - 180f)) { draw(0) } }
    }

/** The sea on one side of the earth, after a [turn] in degrees. */
private fun IconStage.sea(turn: Float): Path =
    Path().apply {
        for (part in 1..2) {
            val coast = pointsOf(part)
            for (index in coast.indices step 2) {
                val (x, y) = turned(coast[index], coast[index + 1], turn * PI.toFloat() / 180)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }

/** Where a point of the globe is after a [turn]. What is behind the globe ends up at its edge. */
private fun turned(x: Float, y: Float, turn: Float): Offset {
    val height = ((y - MIDDLE) / RADIUS).coerceIn(-1f, 1f)
    val width = (RADIUS * sqrt(1f - height * height)).coerceAtLeast(1f)
    // Not every point at the edge of the picture lies exactly on it.
    val place = (x - MIDDLE) / width * 1.012f
    val longitude =
        if (abs(place) < 1f) asin(place)
        // The two sides overlap a little, so that nobody can see where they meet.
        else if (place > 0) QUARTER * 1.05f else -QUARTER * 1.05f
    return Offset(MIDDLE + width * sin((longitude + turn).coerceIn(-QUARTER, QUARTER)), y)
}

private const val MIDDLE = IconSize / 2

/** Of the sea inside of the circle. */
private const val RADIUS = 318f

private const val QUARTER = PI.toFloat() / 2
