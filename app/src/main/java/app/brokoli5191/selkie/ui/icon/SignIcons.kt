package app.brokoli5191.selkie.ui.icon

import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import app.brokoli5191.selkie.R
import kotlin.math.hypot

/** Signs and buttons. */
internal object SignIcons {
    val Error =
        IconAnswer(0.7f) {
            draw(2, 3)
            draw(1) { translate(0f, -84f * bounce(0f)) }
            draw(0) { translate(0f, -50f * bounce(0.08f)) }
        }

    val Warning =
        IconAnswer(0.7f) {
            draw(0, 1)
            draw(3) { translate(0f, -56f * bounce(0f)) }
            draw(2) { translate(0f, -36f * bounce(0.08f)) }
        }

    val Info =
        IconAnswer(0.7f) {
            draw(2, 3)
            draw(1) { translate(0f, -84f * bounce(0f)) }
            draw(0) { translate(0f, -40f * bounce(0.06f)) }
        }

    /** A wave from the first dot to the last one. */
    val MoreVert =
        IconAnswer(0.5f) {
            for ((place, dot) in listOf(2, 1, 0).withIndex()) {
                val size = 1f + 0.5f * bump(place * 0.09f, place * 0.09f + 0.28f)
                draw(dot) { scale(size, size, bounds(dot).center) }
            }
        }

    val Stop =
        IconAnswer(0.65f) {
            val size = 1f - 0.4f * flick()
            draw(0) { scale(size, size, Center) }
        }

    /** It fills and runs out again, like the time of a short video. */
    val PlayArrow =
        IconAnswer(0.65f) {
            draw(0, 2)
            val left = 340f + 330f * share(0.28f, 0.56f)
            val right = 340f + 330f * share(0f, 0.26f)
            inside(left = left, right = right) { draw(0) }
        }

    /** One dot after the other, clockwise, and then what is in the middle. */
    val SelectAll =
        IconAnswer(1.05f) {
            for ((place, dot) in
                listOf(0, 1, 2, 3, 4, 6, 8, 10, 15, 14, 13, 12, 11, 9, 7, 5).withIndex()) {
                val size = again(place * 0.02f)
                draw(dot) { scale(size, size, bounds(dot).center) }
            }
            val size = 1f - 0.3f * flick(at = 0.24f)
            draw(16, 17) { scale(size, size, Center) }
        }

    /** The knobs move along their lines. */
    val Tune =
        IconAnswer(0.9f) {
            val upper = -90f * sway(0f, perSecond = 2.6f)
            val middle = 90f * sway(0.05f, perSecond = 2.6f)
            val lower = -90f * sway(0.1f, perSecond = 2.6f)
            drawBent(0, 1, 2, 3, 4, 5) { contour, x, y ->
                val isAtKnob =
                    when (contour) {
                        5,
                        1,
                        2 -> x > 240f
                        4 -> x < 740f
                        else -> x < 580f
                    }
                val way =
                    when (contour) {
                        5,
                        4 -> upper
                        2,
                        3 -> middle
                        else -> lower
                    }
                Offset(if (isAtKnob) x + way else x, y)
            }
        }

    /** Something moves and leaves its picture behind twice. */
    val Animation =
        IconAnswer(0.75f) {
            val start = Offset(360f, 600f)
            val way = Offset(240f, -240f) * (1f - flick(out = 0.14f))
            val middle = start + way / 2f
            outside(circle(middle, 241f)) { ring(start, 241f, width = 87f) }
            ring(middle, 241f, width = 87f)
            ring(start + way, 241f, width = 87f)
        }

    /** The upper lid goes down to the lower one and opens again. */
    val Visibility =
        IconAnswer(0.5f) {
            val shut = share(0f, 0.1f) - share(0.14f, 0.32f)
            val middle = 461f
            fun lid(contour: Int, x: Float, y: Float): Offset {
                if (y > middle) return Offset(x, y)
                // The edges of the lid change places, so that it is as thick as before.
                val depth = if (contour == 2) 0.72f else 1.39f
                return Offset(x, y + (middle + (middle - y) * depth - y) * shut)
            }
            val eye = Path().apply { addPath(contourPath { addBent(4) { x, y -> lid(4, x, y) } }) }
            drawBent(2, 4) { contour, x, y -> lid(contour, x, y) }
            if (shut < 0.98f) inside(eye) { draw(0, 1) }
        }

    val VisibilityOff = crossedAgain(R.drawable.ic_visibility)

    val NewVisibilityOff = crossingOut(R.drawable.ic_visibility)

    val WifiOff = crossedAgain(R.drawable.ic_wifi)

    val NewWifiOff = crossingOut(R.drawable.ic_wifi)
}

/** A line goes from the upper left to the lower right over what was there [before]. */
private fun crossingOut(@DrawableRes before: Int) =
    IconAnswer(0.42f, before) {
        val way = -700f + 1400f * share(0f, 0.3f)
        outside(half(1f, 1f, way)) { drawBefore() }
        inside(half(1f, 1f, way)) { drawAll() }
    }

/** The line goes away in front of the pen and comes back behind it. */
private fun crossedAgain(@DrawableRes before: Int) =
    IconAnswer(0.46f, before) {
        val gone = half(1f, 1f, -700f + 1400f * share(0f, 0.2f))
        val back = half(1f, 1f, -700f + 1400f * share(0.12f, 0.42f))
        outside(gone) { drawAll() }
        inside(gone) { outside(back) { drawBefore() } }
        inside(back) { drawAll() }
    }

/** Everything that lies less than [distance] from the middle in the direction of [x] and [y]. */
private fun half(x: Float, y: Float, distance: Float): Path {
    val length = hypot(x, y)
    val ahead = Offset(x / length, y / length)
    val aside = Offset(-ahead.y, ahead.x) * (2 * IconSize)
    val edge = Center + ahead * distance
    val far = Center - ahead * (2 * IconSize)
    return Path().apply {
        moveTo(edge.x + aside.x, edge.y + aside.y)
        lineTo(edge.x - aside.x, edge.y - aside.y)
        lineTo(far.x - aside.x, far.y - aside.y)
        lineTo(far.x + aside.x, far.y + aside.y)
        close()
    }
}
