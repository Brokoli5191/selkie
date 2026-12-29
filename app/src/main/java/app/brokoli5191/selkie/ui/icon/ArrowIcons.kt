package app.brokoli5191.selkie.ui.icon

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Arrows, straight and in a circle. */
internal object ArrowIcons {
    val Download = falling(arrow = 0, into = intArrayOf(1), floor = 740f)

    val SystemUpdate = falling(arrow = 1, into = intArrayOf(0), floor = 740f)

    /** The arrow is only to be seen through the window of the box. */
    val Archive = falling(arrow = 0, into = intArrayOf(1, 2, 3), floor = 757f, ceiling = 331f)

    /** It jumps, and the phone gives way when it lands. */
    val InstallMobile =
        IconAnswer(0.9f) {
            draw(0, 1) { translate(0f, 30f * sway(0.26f)) }
            draw(2) { translate(0f, -110f * bounce(0f)) }
        }

    /** Through the door, and the next one comes from outside. */
    val Login =
        IconAnswer(0.8f) {
            draw(0)
            inside(right = 770f) {
                val leaves = share(0f, 0.16f, FastOutLinearInEasing)
                if (leaves < 1f) {
                    draw(1) { translate(650f * leaves, 0f) }
                } else {
                    draw(1, alpha = share(0.16f, 0.24f)) {
                        translate(-460f * (1f - pop(0.16f)), 0f)
                    }
                }
            }
        }

    /** Out of the box and away. A new one grows out of the middle. */
    val OpenInNew =
        IconAnswer(0.8f) {
            draw(0)
            val leaves = share(0f, 0.14f, FastOutLinearInEasing)
            if (leaves < 1f) {
                draw(1, alpha = 1f - leaves) { translate(300f * leaves, -300f * leaves) }
            } else {
                val size = pop(0.14f)
                draw(1) { scale(size, size, Offset(397f, 563f)) }
            }
        }

    /** It stretches like rubber, and its end stays where it is. */
    val ArrowBack =
        IconAnswer(0.6f) {
            draw(0) { scale(1f + 0.3f * sway(0f), 1f, Offset(808f, 480f)) }
        }

    val ChevronRight = IconAnswer(0.75f) { pass(0, x = 330f) }

    val KeyboardArrowDown = IconAnswer(0.75f) { pass(0, y = 330f) }

    /** Each goes where it points to. */
    val SwapHoriz =
        IconAnswer(0.8f) {
            pass(0, x = -430f)
            pass(1, x = 430f, at = 0.05f)
        }

    /** The other way shows, piece by piece. */
    val AltRoute =
        IconAnswer(0.8f) {
            draw(0) { scale(1f, 1f - 0.05f * bump(0.1f, 0.3f), Offset(480f, 888f)) }
            for ((piece, at) in listOf(2 to 0f, 1 to 0.1f)) {
                val size = again(at)
                draw(piece) { scale(size, size, bounds(piece).center) }
            }
        }

    /** It takes the two others back and throws them out again. */
    val Share =
        IconAnswer(0.8f) {
            val first = Offset(240f, 480f)
            ring(first, 84f, width = 88f)
            for ((node, at) in listOf(Offset(720f, 200f) to 0f, Offset(720f, 760f) to 0.05f)) {
                val way = (node - first) * (1f - 0.45f * flick(at))
                val edge = way * (84f / way.getDistance())
                line(first + edge, first + way - edge, width = 75f)
                ring(first + way, 84f, width = 88f)
            }
        }

    val Refresh =
        IconAnswer(0.9f) { runAround(contour = 0, end = 28f, radius = 283f, isClockwise = true) }

    /** The hands of the clock stay where they are. */
    val Update =
        IconAnswer(0.9f) {
            runAround(contour = 0, end = 15f, radius = 322f, isClockwise = true)
            draw(1)
        }

    val History =
        IconAnswer(0.9f) {
            runAround(contour = 0, end = 164f, radius = 322f, isClockwise = false)
            draw(1)
        }

    val BackupRestore =
        IconAnswer(0.9f) {
            runAround(contour = 0, end = 164f, radius = 322f, isClockwise = false)
            val size = 1f + 0.4f * bump(0.45f, 0.75f)
            draw(1) { scale(size, size, Center) }
        }

    /** Two halves of a circle, and one of them runs after the other. */
    val RestartAlt =
        IconAnswer(1f) {
            val center = Offset(480f, 511f)
            val first = share(0f, 0.7f)
            val second = share(0.1f, 0.85f)
            draw(1) { rotate(-360f * first, center) }
            draw(0) { rotate(-360f * second, center) }
        }
}

/** An arrow that falls into something and comes in again from above. What it hits gives way. */
private fun falling(arrow: Int, into: IntArray, floor: Float, ceiling: Float? = null) =
    IconAnswer(0.85f) {
        val top = ceiling ?: -room
        val isBack = time >= 0.14f
        val way =
            if (isBack) (pop(0.14f) - 1f) * (bounds(arrow).bottom - top)
            else share(0f, 0.14f, FastOutLinearInEasing) * (floor - bounds(arrow).top)
        val dent = if (isBack) way.coerceAtLeast(0f) * 0.5f else 0f
        val alpha = if (isBack && ceiling == null) share(0.14f, 0.22f) else 1f
        draw(*into) { translate(0f, dent) }
        inside(top = top, bottom = floor + dent) {
            draw(arrow, alpha = alpha) { translate(0f, way) }
        }
    }

/** What points somewhere goes there, and another one takes its place. */
private fun IconStage.pass(contour: Int, x: Float = 0f, y: Float = 0f, at: Float = 0f) {
    val leaves = share(at, at + 0.12f, FastOutLinearInEasing)
    if (leaves < 1f) {
        draw(contour, alpha = 1f - leaves) { translate(x * leaves, y * leaves) }
    } else {
        val left = 1f - pop(at + 0.12f)
        draw(contour, alpha = share(at + 0.12f, at + 0.2f)) { translate(-x * left, -y * left) }
    }
}

/**
 * The tip of a circle runs around once, and the rest of the circle has trouble to follow it.
 *
 * @param end where the circle ends, in degrees from the right and clockwise
 * @param radius of the middle of its line
 */
private fun IconStage.runAround(
    contour: Int,
    end: Float,
    radius: Float,
    isClockwise: Boolean,
    center: Offset = Center,
) {
    val direction = if (isClockwise) 1 else -1
    val way = share(0f, 0.8f)
    val lag = 150f * sin(PI.toFloat() * way)
    moved({ rotate(direction * (360f * way + 14f * sway(0.55f, perSecond = 3f)), center) }) {
        val gap = sector(center, from = end - direction * 14f, sweep = direction * (14f + lag))
        outside(gap) { draw(contour) }
        val tail = (end + direction * lag) * PI.toFloat() / 180
        dot(center.x + radius * cos(tail), center.y + radius * sin(tail))
    }
}

/** A piece of cake, larger than any icon. */
private fun sector(center: Offset, from: Float, sweep: Float): Path =
    Path().apply {
        moveTo(center.x, center.y)
        arcTo(Rect(center, IconSize), from, sweep, forceMoveTo = false)
        close()
    }
