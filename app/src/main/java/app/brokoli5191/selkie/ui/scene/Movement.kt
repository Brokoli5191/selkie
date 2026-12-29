package app.brokoli5191.selkie.ui.scene

import androidx.compose.ui.geometry.Offset
import kotlin.math.sqrt

/**
 * How a part of a drawing moves by itself. At second 0 it is where it was drawn, so a picture that
 * must not move looks as it was meant.
 */
internal sealed interface Movement {
    /** Tells [part] where to be at the time of the [clock]. */
    fun move(part: PartMove, clock: Clock)

    /** Up and down, like something that swims. */
    data class Bob(val distance: Float, val beat: Beat) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            part.y = distance * beat.at(clock)
        }
    }

    /** To and fro. */
    data class Drift(val distance: Float, val beat: Beat) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            part.x = distance * beat.at(clock)
        }
    }

    /** Swings around [pivot]. */
    data class Tilt(val degrees: Float, val beat: Beat, val pivot: Offset) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            part.pivot = pivot
            part.rotation = degrees * beat.at(clock)
        }
    }

    /** Larger and smaller, like the light of a star. */
    data class Pulse(val share: Float, val beat: Beat) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            part.scale = 1f + share * beat.at(clock)
        }
    }

    /** Wider and narrower, like light on the water. */
    data class Stretch(val share: Float, val beat: Beat) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            part.scaleX = 1f + share * beat.at(clock)
        }
    }

    /**
     * Grows from [pivot] when somebody breathes in. With shares below 0, it shrinks then.
     *
     * @param up how much it grows in its height
     * @param across how much in its width
     */
    data class Breathe(
        val up: Float,
        val across: Float,
        val period: Float,
        val pivot: Offset,
    ) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            val breath = breath(clock.running, period)
            part.pivot = pivot
            part.scaleX = 1f + across * breath
            part.scaleY = 1f + up * breath
        }
    }

    /** Lies on somebody who breathes, and is lifted by that. */
    data class Heave(val distance: Float, val period: Float) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            part.y = -distance * breath(clock.running, period)
        }
    }

    /**
     * On and on in one direction. Nobody sees where it begins again, because the shape repeats
     * after [distance].
     */
    data class Flow(val distance: Float, val period: Float) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            part.x = distance * (setOut(clock.running) / period % 1f)
        }
    }

    /**
     * Leaves the picture on one side and comes back on the other one.
     *
     * @param from where it comes back, compared with where it was drawn
     * @param to where nobody sees it any more
     */
    data class Cross(val from: Float, val to: Float, val period: Float) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            val way = to - from
            part.x = from + way * ((setOut(clock.running) / period - from / way) % 1f)
        }
    }

    /**
     * A drop that falls now and then.
     *
     * @param above where it begins to fall, compared with where it was drawn
     * @param below where nobody sees it any more
     */
    data class Fall(val above: Float, val below: Float, val period: Float) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            val seconds = (clock.running + sqrt(2 * above / GRAVITY)) % period
            val way = GRAVITY / 2 * seconds * seconds - above
            if (way < below) part.y = way else part.scale = 0f
        }
    }

    /**
     * A drop that flies out of the water at [origin] when somebody taps the picture. It was drawn
     * where it turns around.
     */
    data class Splash(val origin: Offset) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            val top = part.pivot
            val half = sqrt(2 * (origin.y - top.y) / GRAVITY)
            // Somebody who has just come up has left drops in the air as well.
            val sinceTop = if (clock.isTapped) clock.sinceTap - half else clock.running
            if (sinceTop < half) {
                part.x = (top.x - origin.x) * sinceTop / half
                part.y = GRAVITY / 2 * sinceTop * sinceTop
            } else {
                part.scale = 0f
            }
        }
    }

    /** Eyes that close for a moment, about once in a [period] and sometimes twice. */
    data class Blink(val period: Float, val pivot: Offset) : Movement {
        override fun move(part: PartMove, clock: Clock) {
            val seconds = clock.running % (period * ROUND)
            part.pivot = pivot
            part.scaleY = MOMENTS.minOf { opennessAfter(seconds - it * period) }
        }

        /** They close faster than they open. */
        private fun opennessAfter(seconds: Float): Float {
            val share = if (seconds < 0f) -seconds / CLOSING else (seconds - CLOSED) / OPENING
            return share.coerceIn(CLOSED_SHARE, 1f)
        }

        private companion object {
            /** In periods. Nobody blinks like a clock. */
            val MOMENTS = listOf(0.5f, 1.4f, 2.6f, 2.66f, 3.5f)
            const val ROUND = 4

            const val CLOSING = 0.07f
            const val CLOSED = 0.04f
            const val OPENING = 0.14f

            /** What can be seen of an eye that is closed. */
            const val CLOSED_SHARE = 0.08f
        }
    }

    companion object {
        /**
         * For example "tilt 4 3.5s 160,90": what it does, how far, how long until it begins again,
         * and around which point. `docs/DRAWINGS.md` explains all of them.
         */
        fun of(text: String): Movement {
            val words = Words(text)
            fun size() = words.sizes.single()
            fun seconds() = words.times.single()
            return when (words.name) {
                "bob" -> Bob(size(), words.beat())
                "drift" -> Drift(size(), words.beat())
                "tilt" -> Tilt(size(), words.beat(), words.point())
                "pulse" -> Pulse(size(), words.beat())
                "stretch" -> Stretch(size(), words.beat())
                "breathe" -> {
                    val (up, across) = words.sizes.let { if (it.size == 1) it + it else it }
                    Breathe(up, across, seconds(), words.point())
                }
                "heave" -> Heave(size(), seconds())
                "flow" -> Flow(size(), seconds())
                "cross" -> Cross(words.sizes[0], words.sizes[1], seconds())
                "fall" -> Fall(words.sizes[0], words.sizes[1], seconds())
                "splash" -> Splash(words.point())
                "blink" -> Blink(seconds(), words.point())
                else -> error("Unknown movement \"$text\"")
            }
        }
    }
}

/** In units of a drawing. A seal takes its time, so this is less than on earth. */
private const val GRAVITY = 300f

/** What stands in a file. How a word looks says what it is. */
private class Words(private val text: String) {
    private val words = text.trim().split(' ')

    val name = words.first()

    val sizes = words.drop(1).mapNotNull { it.toFloatOrNull() }

    /** For example "4.5s". */
    val times = words.drop(1).filter { it.endsWith('s') }.map { it.dropLast(1).toFloat() }

    /** For example "160,90". */
    fun point(): Offset {
        val point = requireNotNull(words.find { ',' in it }) { "No point in \"$text\"" }
        val (x, y) = point.split(',')
        return Offset(x.toFloat(), y.toFloat())
    }

    /** For example "4s", "4s @0.2" for something that is late, or "0.8s x3 7s" with rests. */
    fun beat(): Beat {
        val lag = after('@')?.toFloat() ?: 0f
        val turns = after('x')?.toInt() ?: return Beat(times.single(), lag)
        val (period, every) = times
        return Beat(period, lag, turns, every)
    }

    private fun after(sign: Char) = words.drop(1).find { it.startsWith(sign) }?.drop(1)
}
