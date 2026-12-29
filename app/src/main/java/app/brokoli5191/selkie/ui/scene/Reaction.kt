package app.brokoli5191.selkie.ui.scene

/** What a part of a picture does when somebody taps the picture. */
internal enum class Reaction {
    /** Jumps up and swings a little when it is back. Somebody that soft is longer on the way. */
    Hop {
        override fun move(part: PartMove, clock: Clock, hop: HopMove) {
            part.y -= hop.height
            val stretch = 1f + 0.05f * hop.pace * hop.pace
            part.grow(1 / stretch, stretch)
        }
    },

    /** Gets out of the way of somebody who jumps at it, and comes back when nothing happens. */
    Dodge {
        override fun move(part: PartMove, clock: Clock, hop: HopMove) {
            val seconds = clock.sinceTap
            part.y -= 5f * smooth(seconds / 0.35f) * (1f - smooth((seconds - 0.6f) / 1.6f))
        }
    },

    /** Is gone at once, like a bubble, and another one grows later. */
    Burst {
        override fun move(part: PartMove, clock: Clock, hop: HopMove) {
            if (clock.isTapped) part.grow(smooth((clock.sinceTap - 3f) / 1.5f))
        }
    },

    /** Can only be seen while something bursts. */
    Bang {
        override fun move(part: PartMove, clock: Clock, hop: HopMove) {
            val share = clock.sinceWaking / 0.28f
            part.grow(if (share < 1f) 0.7f + 0.5f * smooth(share) else 0f)
        }
    },

    /** Eyes that are only open for a moment, because somebody has been woken up. */
    Awake {
        override fun move(part: PartMove, clock: Clock, hop: HopMove) {
            part.grow(1f, openness(clock))
        }
    },

    /** The same eyes as long as they are closed. */
    Asleep {
        override fun move(part: PartMove, clock: Clock, hop: HopMove) {
            if (openness(clock) > 0f) part.grow(0f)
        }
    };

    /** Changes where [part] is. */
    abstract fun move(part: PartMove, clock: Clock, hop: HopMove)

    companion object {
        fun of(name: String): Reaction = valueOf(name.replaceFirstChar(Char::uppercase))
    }
}

/** 0 as long as somebody sleeps. */
private fun openness(clock: Clock): Float =
    minOf(clock.sinceWaking / 0.12f, (2.2f - clock.sinceTap) / 0.2f).coerceIn(0f, 1f)

/**
 * Where those are who jump.
 *
 * @param pace how fast, compared with the moment in which they jump
 */
internal class HopMove(val height: Float, val pace: Float)
