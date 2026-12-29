package app.brokoli5191.selkie.ui.icon

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Things that somebody could hold in the hand. */
internal object ThingIcons {
    /** Somebody throws something into it before the lid shuts. */
    val Delete =
        IconAnswer(1f) {
            val rim = 243f
            drawPart(0, 1, 2, 3, top = rim)
            val way = share(0.05f, 0.32f, LinearEasing)
            if (way > 0f && way < 1f) {
                inside(bottom = rim) {
                    dot(x = 10f + 420f * way, y = 70f - 190f * way + 440f * way * way, radius = 60f)
                }
            }
            // The two parts overlap a little, so that nobody can see where they meet.
            drawPart(0, 1, bottom = rim + 10f) {
                rotate(abs(flick(out = 0.1f, stays = 0.18f)) * 28f, Offset(806f, rim))
            }
        }

    val Movie =
        IconAnswer(0.75f) {
            val hinge = 355f
            val isOpen =
                share(0f, 0.16f, LinearOutSlowInEasing) - share(0.2f, 0.27f, FastOutLinearInEasing)
            val rebound = 0.16f * abs(sway(0.27f))
            val dip = 26f * bump(0.27f, 0.4f)
            drawPart(0, 1, top = hinge - 10f) { translate(0f, dip) }
            drawPart(0, 1, bottom = hinge) {
                translate(0f, dip)
                rotate(-22f * (isOpen + rebound), Offset(110f, hinge))
            }
        }

    val Lock =
        IconAnswer(0.8f) {
            val lift = 120f * flick(out = 0.12f, stays = 0.1f)
            moved({ translate(0f, 22f * sway(0.24f)) }) {
                drawBent(0, 1, 2, 3) { contour, x, y ->
                    val isShackle = (contour == 0 || contour == 3) && y < 305f
                    Offset(x, if (isShackle) y - lift else y)
                }
            }
        }

    /** The mixture sways, and bubbles rise from it. */
    val Experiment =
        IconAnswer(1.5f) {
            draw(0, 2)
            val tilt = 72f * sway(0f, perSecond = 1.5f, calm = 2.2f)
            drawBent(1) { _, x, y ->
                // The ends of the surface glide along the sides of the flask.
                val high = ((717f - y) / 154f).coerceIn(0f, 1f)
                Offset(x + 0.85f * tilt * high, y + tilt * high * (x - 480f) / 63f)
            }
            for (bubble in 0 until 3) {
                val start = 0.05f + 0.28f * bubble
                val way = share(start, start + 0.8f, LinearEasing)
                if (way > 0f && way < 1f) {
                    dot(
                        x = 480f + 14f * sin(9f * way + 2f * bubble),
                        y = 540f - 300f * way,
                        radius = 20f + 14f * way,
                        alpha = 1f - share(start + 0.68f, start + 0.8f),
                    )
                }
            }
        }

    /** A sheet of paper looks out. */
    val Folder =
        IconAnswer(0.85f) {
            val out = pop(0f) * (1f - share(0.42f, 0.6f))
            if (out > 0f) {
                val top = 330f - 250f * out
                val sheet =
                    Path().apply {
                        moveTo(530f, 330f)
                        lineTo(530f, top)
                        lineTo(800f, top)
                        lineTo(800f, 330f)
                    }
                inside(bottom = 245f) { lines(sheet, width = 80f) }
            }
            draw(0, 1) { scale(1f, 1f - 0.07f * bump(0.56f, 0.74f), Offset(480f, 808f)) }
        }

    val Link =
        IconAnswer(0.7f) {
            val apart = 78f * flick(out = 0.1f)
            draw(0) { translate(-apart, 0f) }
            draw(1)
            draw(2) { translate(apart, 0f) }
        }

    /** It rolls up and unrolls again. */
    val Bookmark =
        IconAnswer(0.75f) {
            val short = 330f * flick(out = 0.12f)
            drawBent(0, 1) { _, x, y -> Offset(x, if (y > 440f) y - short else y) }
        }

    /** Two teeth further. The axle only feels the push. */
    val Settings =
        IconAnswer(0.8f) {
            draw(0, 1) { rotate(60f * (pop(0f) + pop(0.2f)), Center) }
            val size = 1f - 0.12f * (bump(0f, 0.2f) + bump(0.2f, 0.42f))
            draw(2) { scale(size, size, Center) }
        }

    /** It turns a nut, lets go of it to take back its arm, and turns once more. */
    val Build =
        IconAnswer(1f) {
            val nut = Offset(289f, 290f)
            val first = share(0.16f, 0.3f)
            val second = share(0.48f, 0.62f)
            val arm = share(0f, 0.14f) - first + share(0.32f, 0.46f) - second
            val loose = 44f * (bump(0f, 0.14f) + bump(0.32f, 0.46f))
            val size = 54f * pop(0f) * (1f - share(0.78f, 0.92f))
            if (size > 0f) {
                moved({ rotate(45f + 60f * (first + second), nut) }) { fill(hexagon(nut, size)) }
            }
            draw(0, 1) {
                rotate(-60f * arm + 5f * sway(0.62f, perSecond = 5f, calm = 10f), nut)
                translate(loose, loose)
            }
        }

    /** It sweeps, and the lower end of the brush is always a little behind. */
    val CleaningServices =
        IconAnswer(1f) {
            val swing = sway(0f, perSecond = 2.4f, calm = 3.4f)
            drawBent(0, 1, 2) { _, x, y ->
                val below = (y - 433f) / 495f
                Offset(x + swing * if (below > 0) 150f * below * below else 70f * below, y)
            }
        }

    /** Somebody takes a sip. The saucer stays where it is. */
    val Coffee =
        IconAnswer(1f) {
            draw(4)
            val sip = flick(out = 0.2f, stays = 0.2f)
            draw(0, 1, 2, 3) {
                translate(top = -70f * sip)
                rotate(-14f * sip, Offset(437f, 717f))
            }
        }

    /** Snip, snip. */
    val ContentCut =
        IconAnswer(0.85f) {
            val open = 24f * sway(0f, perSecond = 3.4f, calm = 4.5f)
            val falling = turn(open)
            val rising = turn(-open)
            drawBent(0, 1, 2, 3, 4) { contour, x, y ->
                // One half goes from the upper left to the lower right, the other one is the rest.
                val isFalling =
                    when (contour) {
                        0 -> x + y < 715f || abs(y - x) < 100f
                        else -> contour == 2
                    }
                if (isFalling) falling.move(x, y) else rising.move(x, y)
            }
        }

    val Palette =
        IconAnswer(0.85f) {
            draw(0, 6)
            for ((place, paint) in listOf(2, 3, 4, 5).withIndex()) {
                val size = again(place * 0.06f)
                draw(paint) { scale(size, size, bounds(paint).center) }
            }
        }

    /** First it is whole. Then somebody bites, and there are crumbs. */
    val Cookie =
        IconAnswer(1f) {
            val bite = 1f - share(0f, 0.1f) + share(0.24f, 0.31f, FastOutLinearInEasing)
            val away = 34f * sway(0.27f, perSecond = 4.5f, calm = 9f)
            moved({ translate(-away, away) }) {
                draw(3, 4, 5)
                if (bite >= 1f) {
                    draw(0, 1)
                } else {
                    val mouth = circle(Offset(800f, 160f), 430f * bite + 1f)
                    inside(mouth) { draw(0, 1) }
                    outside(mouth) { ring(Center, 361f, width = 90f) }
                }
            }
            val flies = share(0.27f, 0.75f, LinearEasing)
            if (flies > 0f && flies < 1f) {
                for ((x, y, size) in Crumbs) {
                    dot(
                        x = 740f + x * flies,
                        y = 260f + y * flies + 420f * flies * flies,
                        radius = size,
                        alpha = 1f - share(0.5f, 0.75f),
                    )
                }
            }
        }

    /** Around once, with the glass always upright. */
    val Search =
        IconAnswer(0.65f) {
            val angle = 2 * PI.toFloat() * share(0f, 0.6f)
            drawAll { translate(110f * sin(angle), 110f * (cos(angle) - 1f)) }
        }
}

private fun hexagon(center: Offset, radius: Float): Path =
    Path().apply {
        for (corner in 0..5) {
            val angle = PI.toFloat() / 3 * corner
            val x = center.x + radius * cos(angle)
            val y = center.y + radius * sin(angle)
            if (corner == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

/** Where they fly to, and how large they are. */
private val Crumbs =
    listOf(Triple(70f, -380f, 40f), Triple(270f, -230f, 32f), Triple(210f, 10f, 36f))

/** Around the middle of an icon, by some degrees. */
private fun turn(degrees: Float): Turn {
    val angle = degrees * PI.toFloat() / 180
    return Turn(cos(angle), sin(angle))
}

private class Turn(private val cos: Float, private val sin: Float) {
    fun move(x: Float, y: Float): Offset {
        val fromX = x - Center.x
        val fromY = y - Center.y
        return Offset(
            Center.x + fromX * cos - fromY * sin,
            Center.y + fromX * sin + fromY * cos,
        )
    }
}
