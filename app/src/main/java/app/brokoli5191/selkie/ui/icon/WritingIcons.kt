package app.brokoli5191.selkie.ui.icon

import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.sin

/** What somebody writes, draws or crosses out. */
internal object WritingIcons {
    val Article =
        IconAnswer(0.55f) {
            draw(0, 1)
            write(5, at = 0f)
            write(4, at = 0.08f)
            write(3, at = 0.16f)
        }

    val Subtitles =
        IconAnswer(0.9f) {
            draw(0, 1)
            draw(5) { again(0f).let { scale(it, it, bounds(5).center) } }
            write(4, at = 0.04f)
            write(3, at = 0.14f)
            draw(6) { again(0.24f).let { scale(it, it, bounds(6).center) } }
        }

    val PlaylistPlay =
        IconAnswer(0.85f) {
            write(2, at = 0f)
            write(1, at = 0.07f)
            write(0, at = 0.14f)
            draw(3) { translate(70f * sway(0.22f), 0f) }
        }

    /** Counts to three. */
    val NumberedList =
        IconAnswer(0.85f) {
            draw(3, 4, 5)
            for (place in 0..2) {
                val number = 2 - place
                val size = again(0.1f * place)
                draw(number) { scale(size, size, bounds(number).center) }
            }
        }

    /** Both are ticked off once more. */
    val Checklist =
        IconAnswer(0.5f) {
            draw(2, 3)
            write(UpperTick, at = 0f)
            write(LowerTick, at = 0.15f)
        }

    /** The first line and the last one change places, and then they think better of it. */
    val Sort =
        IconAnswer(0.85f) {
            val way = 422f * flick(out = 0.18f, stays = 0.08f)
            draw(1)
            draw(2) { translate(0f, way) }
            draw(0) { translate(0f, -way) }
        }

    /** Text comes onto the board. */
    val ContentPaste =
        IconAnswer(0.75f) {
            draw(0, 1, 2)
            val alpha = 1f - share(0.55f, 0.72f)
            val first = share(0.02f, 0.2f)
            val second = share(0.14f, 0.3f)
            if (first > 0f) {
                line(
                    Offset(320f, 460f),
                    Offset(320f + 320f * first, 460f),
                    width = 76f,
                    alpha = alpha,
                )
            }
            if (second > 0f) {
                line(
                    Offset(320f, 610f),
                    Offset(320f + 200f * second, 610f),
                    width = 76f,
                    alpha = alpha,
                )
            }
        }

    /** The copy lies on the original and slides off it. */
    val ContentCopy =
        IconAnswer(0.75f) {
            val back = flick(out = 0.12f)
            draw(2)
            draw(0, 1) { translate(-171f * back, 171f * back) }
        }

    /** Along a short line, and the line can be seen until the pencil is back. */
    val Edit =
        IconAnswer(0.85f) {
            val way = share(0f, 0.42f, LinearEasing)
            val home = share(0.46f, 0.66f)
            val stroke = sin(way * 6 * PI.toFloat()) * (1f - home)
            val along = 300f * way * (1f - home)
            if (way > 0f) {
                line(
                    from = Offset(180f, 850f),
                    to = Offset(180f + 300f * way, 850f),
                    width = 70f,
                    alpha = 1f - share(0.5f, 0.75f),
                )
            }
            val size = 1f - 0.16f * bump(0f, 0.66f)
            draw(0, 1) {
                translate(along, -26f * bump(0f, 0.66f))
                rotate(stroke * 7f, Offset(150f, 810f))
                scale(size, size, Offset(150f, 810f))
            }
        }

    /** Waits for the next command. */
    val Terminal =
        IconAnswer(0.8f) {
            draw(0, 1)
            draw(2) { translate(40f * sway(0f), 0f) }
            val isDark = time in 0.01f..0.17f || time in 0.35f..0.53f
            if (!isDark) draw(3)
        }

    /** The brackets make room for a line between them. */
    val Code =
        IconAnswer(0.8f) {
            val room = 46f * flick(out = 0.14f, stays = 0.18f)
            draw(0) { translate(-room, 0f) }
            draw(1) { translate(room, 0f) }
            fun point(share: Float) = Offset(422f + 116f * share, 690f - 420f * share)
            val written = share(0.05f, 0.2f)
            val gone = share(0.3f, 0.46f)
            if (written > gone) line(point(gone), point(written))
        }

    /** Hangs by its tip and swings. */
    val Label =
        IconAnswer(1f) {
            drawAll { rotate(17f * sway(0f, perSecond = 2.4f, calm = 4f), Offset(866f, 480f)) }
        }

    /** The first letters nod, and out of them comes the other one. */
    val Translate =
        IconAnswer(0.8f) {
            draw(1) { translate(0f, 46f * sway(0f)) }
            val size = again(0.05f)
            draw(0, 2) { scale(size, size, Offset(560f, 560f)) }
        }

    val HighQuality =
        IconAnswer(0.75f) {
            draw(3, 4)
            draw(1) { translate(0f, -90f * bounce(0f)) }
            draw(0, 2) { translate(0f, -90f * bounce(0.09f)) }
        }

    val Check = IconAnswer(0.32f) { if (time < 0.31f) write(Tick, at = 0f) else draw(0) }

    /** Where there was none before. */
    val NewCheck =
        IconAnswer(0.36f) {
            val way = share(0.03f, 0.34f)
            if (way >= 1f) draw(0) else if (way > 0f) lines(Tick.part(0f, way))
        }

    /** Crossed out once more, with two strokes. */
    val Close =
        IconAnswer(0.42f) {
            write(listOf(Offset(257f, 257f), Offset(703f, 703f)), at = 0f)
            write(listOf(Offset(703f, 257f), Offset(257f, 703f)), at = 0.1f)
        }

    val Add =
        IconAnswer(0.75f) {
            val across = 242f * again(0f)
            val down = 242f * again(0.06f)
            line(Offset(480f - across, 480f), Offset(480f + across, 480f))
            line(Offset(480f, 480f - down), Offset(480f, 480f + down))
        }
}

/** The middle of the line of a check mark. */
private val Tick = listOf(Offset(211f, 491f), Offset(382f, 663f), Offset(749f, 295f))

/** The same for the small ones of the list. */
private val UpperTick = listOf(Offset(137f, 298f), Offset(223f, 384f), Offset(392f, 214f))
private val LowerTick = UpperTick.map { it + Offset(0f, 320f) }
