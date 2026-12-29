package app.brokoli5191.selkie.ui.icon

import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.sin

/** Phones, what is in them, and what makes a sound. */
internal object DeviceIcons {
    /** The clapper is always a little late. */
    val Notifications =
        IconAnswer(1.1f) {
            val top = Offset(480f, 118f)
            val swing = 17f * sway(0f, perSecond = 2.9f, calm = 4.2f)
            val clapper = 17f * sway(0.09f, perSecond = 2.9f, calm = 4.2f)
            draw(2) { rotate(swing * 0.4f - clapper * 0.9f, top) }
            draw(0, 3) { rotate(swing, top) }
        }

    /** Two small jumps, and it is a little flatter whenever it lands. */
    val MusicNote =
        IconAnswer(0.8f) {
            val foot = Offset(397f, 849f)
            fun jump(at: Float) = 4 * share(at, at + 0.22f, LinearEasing).let { it * (1 - it) }
            val up = 130f * jump(0.05f) + 90f * jump(0.33f)
            val flat = 0.13f * (bump(0f, 0.1f) + bump(0.26f, 0.35f) + bump(0.54f, 0.68f))
            draw(0) {
                translate(0f, -up)
                rotate(9f * jump(0.05f) - 9f * jump(0.33f), foot)
                scale(1f + flat * 0.8f, 1f - flat, foot)
            }
        }

    /** The light on a record goes around with it. */
    val Album =
        IconAnswer(1.1f) {
            drawAll()
            val way = share(0f, 1f)
            val alpha = share(0f, 0.12f) - share(0.85f, 1.05f)
            for (start in listOf(-75f, 105f)) {
                val shine = Path().apply { addArc(Rect(Center, 240f), start + 360f * way, 42f) }
                lines(shine, width = 60f, alpha = alpha)
            }
        }

    /** As if there was music. */
    val GraphicEq =
        IconAnswer(1.1f) {
            val loud = share(0f, 0.1f) - share(0.7f, 1f)
            for ((place, bar) in listOf(2, 0, 1, 3, 4).withIndex()) {
                val height = bounds(bar).height
                val wave = sin(time * 2 * PI.toFloat() * 3.1f + place * 2.3f)
                val longer = loud * (480f + 300f * wave - height) / 2
                val middle = bounds(bar).center.y
                drawBent(bar) { _, x, y -> Offset(x, if (y < middle) y - longer else y + longer) }
            }
        }

    /** Somebody speaks. */
    val Mic =
        IconAnswer(0.9f) {
            drawAll()
            val calm = share(0f, 0.08f) - share(0.6f, 0.85f)
            val loudness = calm * (0.55f + 0.45f * sin(time * 2 * PI.toFloat() * 4.3f))
            inside(top = 480f - 314f * loudness) { draw(2) }
        }

    /** The waves go out one after the other. */
    val Wifi =
        IconAnswer(0.8f) {
            val source = Offset(480f, 745f)
            for ((wave, at) in listOf(0 to 0f, 1 to 0.1f, 2 to 0.2f)) {
                val size = again(at)
                val wide = 0.7f + 0.3f * size
                draw(wave, alpha = size) {
                    scale(wide, wide, if (wave == 0) bounds(0).center else source)
                }
            }
        }

    /** One bar after the other grows. */
    val SignalCellularAlt =
        IconAnswer(0.85f) {
            for (bar in 0..2) {
                val place = bounds(bar)
                val short = (1f - again(bar * 0.08f)) * (place.height - place.width)
                // Only the upper end moves, so that both of them stay round.
                drawBent(bar) { _, x, y -> Offset(x, if (y < place.center.y) y + short else y) }
            }
        }

    /** One lamp after the other. */
    val Lan =
        IconAnswer(0.75f) {
            drawAll()
            for ((place, lamp) in listOf(1, 2, 3).withIndex()) {
                draw(lamp, alpha = bump(place * 0.14f, place * 0.14f + 0.4f))
            }
        }

    /** The needle falls back and comes up again. */
    val Speed =
        IconAnswer(0.9f) {
            draw(1)
            draw(0) { rotate(-140f * flick(out = 0.18f), Offset(480f, 560f)) }
        }

    /** As if it was charging. */
    val Battery =
        IconAnswer(0.75f) {
            val empty = 280f * flick(out = 0.12f)
            drawBent(0, 1) { contour, x, y ->
                Offset(x, if (contour == 1 && y > 300f) y + empty else y)
            }
        }

    /** The contacts, one after the other. */
    val SdCard =
        IconAnswer(0.8f) {
            draw(3, 4)
            for (contact in 0..2) {
                val size = again(contact * 0.07f)
                draw(contact) { scale(1f, size, bounds(contact).topCenter) }
            }
        }

    /** The lamp shows that it works. */
    val HardDrive =
        IconAnswer(0.7f) {
            draw(0, 2, 3)
            val isDark = time in 0.02f..0.12f || time in 0.22f..0.3f || time in 0.4f..0.56f
            if (!isDark) draw(1)
        }

    val Vibration =
        IconAnswer(0.85f) {
            val calm = 1f - share(0.3f, 0.6f)
            draw(0, 1, 2) { translate(26f * calm * sin(time * 2 * PI.toFloat() * 17f), 0f) }
            for ((wave, at) in listOf(4 to 0f, 6 to 0f, 3 to 0.09f, 5 to 0.09f)) {
                val size = again(at)
                draw(wave, alpha = size) { scale(1f, size.coerceAtLeast(0f), bounds(wave).center) }
            }
        }
}
