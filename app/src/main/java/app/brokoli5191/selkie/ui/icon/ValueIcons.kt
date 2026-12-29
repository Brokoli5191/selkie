package app.brokoli5191.selkie.ui.icon

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.sign

/** What somebody stands for. */
internal object ValueIcons {
    /** It beats, first a little and then with all its strength. */
    val Favorite =
        IconAnswer(0.6f) {
            val size = 1f + 0.12f * bump(0f, 0.18f) + 0.22f * bump(0.18f, 0.48f)
            drawAll { scale(size, size, Offset(480f, 500f)) }
        }

    /** The bowls go up and down, and the stand does not move. */
    val Balance =
        IconAnswer(1.4f) {
            val beam = 243f
            val tilt = 0.3f * sway(0f, perSecond = 1.7f, calm = 2.6f)
            draw(3)
            drawBent(0, 1, 2) { _, x, y ->
                val aside = x - 480f
                val below = (y - beam).coerceAtLeast(0f)
                val isBowl = y < 690f && (abs(aside) > 180f || abs(aside) > 100f && y > 300f)
                val share =
                    if (isBowl) {
                        // A bowl hangs from one place of the beam and stays level.
                        lerp(aside, sign(aside) * 264f, (below / 100f).coerceAtMost(1f))
                    } else {
                        aside * (1f - below / 70f).coerceAtLeast(0f)
                    }
                Offset(x, y + tilt * share)
            }
        }

    /** Something flies against it and has to turn back. */
    val Shield =
        IconAnswer(0.85f) {
            val hit = 0.16f
            draw(0, 1) { translate(-46f * sway(hit, perSecond = 4f), 0f) }
            val way = share(0f, hit, FastOutLinearInEasing)
            val back = share(hit, 0.5f, LinearOutSlowInEasing)
            if (way > 0f && back < 1f) {
                val outside = IconSize + room
                dot(
                    x = outside + (866f - outside) * (way - back),
                    y = 240f + 180f * way + 220f * back,
                    radius = 50f,
                    alpha = 1f - share(0.34f, 0.5f),
                )
            }
        }
}
