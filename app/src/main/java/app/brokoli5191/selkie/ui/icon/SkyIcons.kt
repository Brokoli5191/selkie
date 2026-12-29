package app.brokoli5191.selkie.ui.icon

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** The earth and what is above it, and a bug. */
internal object SkyIcons {
    /** The rays, one after the other. */
    val LightMode =
        IconAnswer(0.95f) {
            draw(0, 1)
            rays(listOf(4, 8, 3, 7, 5, 9, 2, 6), inner = 250f)
        }

    /** Stars come out beside it. */
    val DarkMode =
        IconAnswer(0.95f) {
            draw(0, 1)
            val large = pop(0.02f) * (1f - share(0.55f, 0.75f))
            val small = pop(0.16f) * (1f - share(0.68f, 0.88f))
            if (large > 0f) fill(star(Offset(655f, 250f), 135f * large))
            if (small > 0f) fill(star(Offset(845f, 330f), 85f * small))
        }

    /** The rays, one after the other. */
    val Routine =
        IconAnswer(0.95f) {
            draw(0, 1)
            draw(2)
            rays(listOf(3, 5, 7, 9, 4, 6, 8, 10), inner = 366f)
        }

    /** The dark half goes away like that of the moon and comes back. */
    val Contrast =
        IconAnswer(0.8f) {
            val light = flick(out = 0.16f, stays = 0.04f).coerceIn(-0.4f, 1f)
            drawBent(0, 1) { contour, x, y ->
                val isEdge = contour == 1 && x < 524f
                val half = 313f * sqrt((1f - ((y - 480f) / 313f).let { it * it }).coerceAtLeast(0f))
                Offset(if (isEdge) x - (half + 37f * (half / 313f)) * light else x, y)
            }
        }

    /** The empty half fills with ink from below, which runs out again. */
    val InvertColors =
        IconAnswer(1.05f) {
            val half = bounds(1)
            val full = share(0f, 0.36f) * (1f - share(0.55f, 0.95f))
            val level = half.bottom - half.height * full
            drawBent(0, 1) { contour, x, y ->
                Offset(x, if (contour == 1) minOf(y, level) else y)
            }
        }

    /** The small stars twinkle, one after the other. */
    val AutoAwesome =
        IconAnswer(0.9f) {
            val size = 1f - 0.2f * flick(at = 0.12f)
            draw(1, 2) { scale(size, size, bounds(1).center) }
            for ((star, at) in listOf(0 to 0f, 3 to 0.16f)) {
                val small = again(at)
                draw(star) { scale(small, small, bounds(star).center) }
            }
        }

    /** It runs into the ground, the next one strikes, and there is a short flicker. */
    val Bolt =
        IconAnswer(0.52f) {
            val gone = share(0f, 0.09f, FastOutLinearInEasing)
            val struck = share(0.09f, 0.19f, FastOutLinearInEasing)
            val isDark = time in 0.25f..0.3f || time in 0.36f..0.39f
            if (gone < 1f) inside(top = IconSize * gone) { drawAll() }
            else if (!isDark) inside(bottom = IconSize * struck) { drawAll() }
        }

    /** The sun comes up behind the mountains, and then they do so as well. */
    val Image =
        IconAnswer(0.9f) {
            draw(0, 1)
            inside(203f, 203f, 757f, 757f) {
                val up = share(0.02f, 0.3f, LinearOutSlowInEasing)
                if (up > 0f) dot(360f, 700f - 350f * up, 52f, alpha = 1f - share(0.55f, 0.8f))
                draw(3) { translate(0f, 260f * flick(out = 0.1f)) }
            }
        }

    /** The sun goes down behind the mountains and comes up again. */
    val Wallpaper =
        IconAnswer(0.9f) {
            val out = 44f * flick(out = 0.12f)
            draw(3) { translate(-out, -out) }
            draw(4) { translate(out, -out) }
            draw(0) { translate(-out, out) }
            draw(1) { translate(out, out) }
            draw(2)
            inside(bottom = 640f) { draw(5) { translate(0f, 330f * flick(out = 0.18f)) } }
        }

    /** It crawls, with its legs one after the other. */
    val BugReport =
        IconAnswer(0.75f) {
            val calm = share(0f, 0.05f) - share(0.45f, 0.72f)
            val step = time * 2 * PI.toFloat() * 5.5f
            val up = 80f * bump(0f, 0.72f)
            drawBent(0, 1, 2, 3) { contour, x, y ->
                val isLeft = x < 480f
                val out =
                    if (contour == 0 && y > 280f) (abs(x - 480f) - 240f).coerceIn(0f, 90f) / 90f
                    else 0f
                val leg = if (y < 430f) 0 else if (y < 580f) 1 else 2
                val phase = step + leg * 2.1f + if (isLeft) 0f else PI.toFloat()
                Offset(x, y - up + 46f * out * calm * sin(phase))
            }
        }
}

private fun star(center: Offset, size: Float): Path =
    Path().apply {
        moveTo(center.x, center.y - size)
        for ((x, y) in listOf(1f to 0f, 0f to 1f, -1f to 0f, 0f to -1f)) {
            quadraticTo(center.x, center.y, center.x + x * size, center.y + y * size)
        }
        close()
    }

/** They grow again from where they begin, [inner] away from the middle. */
private fun IconStage.rays(rays: List<Int>, inner: Float) {
    for ((place, ray) in rays.withIndex()) {
        val size = again(place * 0.035f)
        val way = bounds(ray).center - Center
        draw(ray) { scale(size, size, Center + way * (inner / way.getDistance())) }
    }
}
