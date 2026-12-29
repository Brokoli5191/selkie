package app.brokoli5191.selkie.ui.component

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp
import app.brokoli5191.selkie.color.withTone
import app.brokoli5191.selkie.ui.theme.isDark
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

/** @param search how much it is on its way to and fro, instead of at the end of the wave */
internal class SwimmerPlace(
    val share: Float,
    val search: Float,
    val isFinishing: Boolean,
    val emergence: Float,
)

internal class SwimmerColors(val water: Color, val head: Color, val muzzle: Color, val ink: Color)

/**
 * A light seal in both themes, because a dark one on a dark card would only be a hole with eyes.
 */
internal fun swimmerColors(colors: ColorScheme) =
    SwimmerColors(
        water = colors.primary,
        head = colors.primary.withTone(if (colors.isDark) 90 else 80),
        muzzle = colors.primary.withTone(98),
        ink = colors.primary.withTone(15),
    )

internal fun mixed(one: SwimmerColors, other: SwimmerColors, share: Float) =
    SwimmerColors(
        water = lerp(one.water, other.water, share),
        head = lerp(one.head, other.head, share),
        muzzle = lerp(one.muzzle, other.muzzle, share),
        ink = lerp(one.ink, other.ink, share),
    )

/** The seal on its way along a line of water. All lengths are in dp. */
internal class Swimmer {
    private val face = SealFace()
    private val wave = Path()
    private val air = Path()

    fun DrawScope.draw(
        width: Float,
        place: SwimmerPlace,
        seconds: Float,
        isWavy: Boolean,
        colors: SwimmerColors,
    ) {
        val way = 2 * PI.toFloat() * seconds / THERE_AND_BACK
        val center =
            lerp(
                lerp(SIDE, width - SIDE, place.share),
                width / 2 + (width / 2 - SIDE) * sin(way),
                place.search,
            )
        val left = if (place.isFinishing) 0f else center - SIDE - TRAIL * cos(way).coerceAtLeast(0f)
        val right =
            if (place.isFinishing) width else center + SIDE - TRAIL * cos(way).coerceAtMost(0f)
        val start = lerp(0f, left, place.search).coerceAtLeast(0f)
        val end = lerp(center + SIDE, right, place.search).coerceAtMost(width)
        val water = Water(seconds, height = if (isWavy) WAVE_HEIGHT else 0f)

        val track = colors.water.copy(alpha = 0.24f)
        drawTrack(track, 0f, start - GAP)
        drawTrack(track, end + GAP, width)
        air.enclose(water, center - SIDE, center + SIDE)
        clipPath(air) { drawHead(center, water, place.emergence, seconds, colors) }
        wave.follow(water, start + LINE / 2, end - LINE / 2)
        drawPath(
            path = wave,
            color = colors.water,
            style = Stroke(LINE, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    private fun DrawScope.drawTrack(color: Color, start: Float, end: Float) {
        if (end - start < LINE) return
        drawLine(
            color = color,
            start = Offset(start + LINE / 2, LEVEL),
            end = Offset(end - LINE / 2, LEVEL),
            strokeWidth = LINE,
            cap = StrokeCap.Round,
        )
    }

    private fun DrawScope.drawHead(
        center: Float,
        water: Water,
        emergence: Float,
        seconds: Float,
        colors: SwimmerColors,
    ) {
        val surface = Offset(center, water.at(center) + (1f - emergence) * SWIMMER_HEIGHT)
        withTransform({
            // It only leans a little into the wave, so it does not look seasick.
            rotate(degrees = 0.4f * water.slopeAt(center), pivot = surface)
            translate(surface.x, surface.y)
            scale(2 * HALF / SealFace.WIDTH, pivot = Offset.Zero)
        }) {
            with(face) { draw(colors.head, colors.muzzle, colors.ink, openEyes(seconds)) }
        }
    }

    /** Closed for a moment every few seconds. */
    private fun openEyes(seconds: Float): Float {
        val sinceMiddle = abs((seconds % BLINK) - (BLINK - 0.2f))
        return (sinceMiddle / 0.1f).coerceIn(0.1f, 1f)
    }
}

private class Water(private val seconds: Float, private val height: Float) {
    /** The waves come towards the seal. */
    private fun phase(x: Float) = 2 * PI.toFloat() * (x / WAVE_LENGTH + seconds / WAVE_SECONDS)

    fun at(x: Float): Float = LEVEL + height * sin(phase(x))

    /** In degrees. */
    fun slopeAt(x: Float): Float {
        val slope = height * cos(phase(x)) * 2 * PI.toFloat() / WAVE_LENGTH
        return atan(slope) * 180 / PI.toFloat()
    }
}

private fun Path.follow(water: Water, start: Float, end: Float) {
    rewind()
    moveTo(start, water.at(start))
    var x = start + STEP
    while (x < end) {
        lineTo(x, water.at(x))
        x += STEP
    }
    lineTo(end.coerceAtLeast(start), water.at(end.coerceAtLeast(start)))
}

/** Everything above the water. */
private fun Path.enclose(water: Water, start: Float, end: Float) {
    follow(water, start, end)
    lineTo(end, -SWIMMER_HEIGHT)
    lineTo(start, -SWIMMER_HEIGHT)
    close()
}

/** Of all of it: the head and the water that it swims in. */
internal const val SWIMMER_HEIGHT = 30f

/** The middle of the water, seen from the top. */
private const val LEVEL = 25f

/** From the middle of the head to its side. */
private const val HALF = 14f

/** From the middle of the head to where the water around it ends. */
private const val SIDE = 17f

private const val LINE = 4f
private const val GAP = 4f
private const val WAVE_LENGTH = 40f
private const val WAVE_HEIGHT = 3f
private const val WAVE_SECONDS = 1.6f

/** Between two corners of what looks like a curve. */
private const val STEP = 2f

/** What the seal leaves behind on its way to and fro. */
private const val TRAIL = 48f
private const val THERE_AND_BACK = 5f
private const val BLINK = 4.6f
