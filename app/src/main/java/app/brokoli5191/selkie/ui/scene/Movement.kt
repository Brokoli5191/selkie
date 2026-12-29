package app.brokoli5191.selkie.ui.scene

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * How a part of a drawing moves by itself, again and again. At second 0 it is where it was drawn,
 * so a picture that must not move looks as it was meant.
 */
internal sealed interface Movement {
    /** Tells [part] where to be after some [seconds]. */
    fun move(part: PartMove, seconds: Float)

    /** Up and down, like something that swims. */
    data class Bob(val distance: Float, val period: Float) : Movement {
        override fun move(part: PartMove, seconds: Float) {
            part.y = distance * wave(seconds, period)
        }
    }

    /** To and fro. */
    data class Drift(val distance: Float, val period: Float) : Movement {
        override fun move(part: PartMove, seconds: Float) {
            part.x = distance * wave(seconds, period)
        }
    }

    /** Swings around [pivot]. */
    data class Tilt(val degrees: Float, val period: Float, val pivot: Offset) : Movement {
        override fun move(part: PartMove, seconds: Float) {
            part.pivot = pivot
            part.rotation = degrees * wave(seconds, period)
        }
    }

    /**
     * On and on in one direction. Nobody sees where it begins again, because the shape repeats
     * after [distance].
     */
    data class Flow(val distance: Float, val period: Float) : Movement {
        override fun move(part: PartMove, seconds: Float) {
            part.x = distance * share(seconds, period)
        }
    }

    /** Eyes that close for a moment. */
    data class Blink(val period: Float, val pivot: Offset) : Movement {
        override fun move(part: PartMove, seconds: Float) {
            val untilClosed = abs(seconds % period - period / 2)
            part.pivot = pivot
            part.scaleY = (untilClosed / HalfBlink).coerceIn(0.08f, 1f)
        }

        private companion object {
            const val HalfBlink = 0.09f
        }
    }

    /** Larger and smaller, like the light of a star. */
    data class Pulse(val share: Float, val period: Float) : Movement {
        override fun move(part: PartMove, seconds: Float) {
            part.scale = 1f + share * wave(seconds, period)
        }
    }

    companion object {
        /**
         * For example "tilt 4 3.5s 160,90": what it does, how far, how long until it begins again,
         * and around which point.
         */
        fun of(text: String): Movement {
            val words = text.trim().split(' ')
            val numbers = words.drop(1).filter { ',' !in it && !it.endsWith('s') }
            val period = words.first { it != words[0] && it.endsWith('s') }.dropLast(1).toFloat()
            val pivot = words.find { ',' in it }?.let(::point)
            fun size() = numbers.single().toFloat()
            fun pivot() = requireNotNull(pivot) { "No point in \"$text\"" }
            return when (words[0]) {
                "bob" -> Bob(size(), period)
                "drift" -> Drift(size(), period)
                "tilt" -> Tilt(size(), period, pivot())
                "flow" -> Flow(size(), period)
                "blink" -> Blink(period, pivot())
                "pulse" -> Pulse(size(), period)
                else -> error("Unknown movement \"$text\"")
            }
        }

        private fun point(text: String): Offset {
            val (x, y) = text.split(',')
            return Offset(x.toFloat(), y.toFloat())
        }
    }
}

private fun wave(seconds: Float, period: Float): Float =
    sin(2 * PI * share(seconds, period)).toFloat()

/** How much of the current [period] has passed, from 0 to 1. */
private fun share(seconds: Float, period: Float): Float = seconds % period / period
