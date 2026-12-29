package app.brokoli5191.selkie.ui.icon

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * What an icon does when somebody taps it. Only that part of it moves that would do so in reality,
 * and in the end it looks as it did before.
 *
 * @param seconds how long it takes
 * @param before another icon that this one grows out of
 * @param draw draws what is to be seen at [IconStage.time]
 */
internal class IconAnswer(
    val seconds: Float,
    val before: Int? = null,
    val draw: IconStage.() -> Unit,
)

/**
 * Where the parts of an icon move.
 *
 * Its contours are numbered in the order of its file. Those that run the other way round are holes,
 * if they are drawn together with what is around them.
 */
internal class IconStage(
    private val icon: IconContours,
    private val before: IconContours? = null,
) {
    /** Seconds since the tap. */
    var time = 0f
        private set

    /** How much free space there is around the icon. */
    var room = 0f
        private set

    private var color = Color.Unspecified
    private lateinit var scope: DrawScope
    private val path = Path()

    fun show(answer: IconAnswer, on: DrawScope, time: Float, room: Float, color: Color) {
        this.time = time
        this.color = color
        scope = on
        val scale = on.size.width / IconSize
        this.room = room / scale
        on.scale(scale, Offset.Zero) {
            inset(0f, 0f, size.width - IconSize, size.height - IconSize) {
                answer.draw(this@IconStage)
            }
        }
    }

    // What there is to see

    fun bounds(contour: Int): Rect = icon.bounds[contour]

    /** Some contours as one shape. */
    fun draw(vararg contours: Int, alpha: Float = 1f, move: DrawTransform.() -> Unit = {}) {
        path.rewind()
        for (contour in contours) add(icon.all[contour])
        fill(path, alpha, move)
    }

    fun drawAll(alpha: Float = 1f, move: DrawTransform.() -> Unit = {}) = drawAll(icon, alpha, move)

    /**
     * What of some contours lies between two heights. Unlike [inside] it has smooth edges when it
     * is turned.
     */
    fun drawPart(
        vararg contours: Int,
        top: Float = 0f,
        bottom: Float = IconSize,
        move: DrawTransform.() -> Unit = {},
    ) {
        path.rewind()
        for (contour in contours) add(icon.all[contour].between(top, bottom))
        fill(path, move = move)
    }

    /** The icon that this one grows out of. */
    fun drawBefore() = before?.let { drawAll(it, 1f) {} }

    private fun drawAll(icon: IconContours, alpha: Float, move: DrawTransform.() -> Unit) {
        path.rewind()
        icon.all.forEach(::add)
        fill(path, alpha, move)
    }

    /** Some contours as one shape, with every point of them where [bend] wants to have it. */
    inline fun drawBent(vararg contours: Int, bend: (contour: Int, x: Float, y: Float) -> Offset) =
        fill(
            contourPath {
                for (contour in contours) addBent(contour) { x, y -> bend(contour, x, y) }
            },
        )

    inline fun contourPath(build: IconStage.() -> Unit): Path {
        startPath()
        build()
        return currentPath()
    }

    /** Only inside of [contourPath]. */
    inline fun addBent(contour: Int, bend: (x: Float, y: Float) -> Offset) {
        val points = pointsOf(contour)
        for (index in points.indices step 2) {
            addPoint(index == 0, bend(points[index], points[index + 1]))
        }
        closePath()
    }

    fun startPath() = path.rewind()

    fun currentPath() = path

    fun pointsOf(contour: Int): FloatArray = icon.all[contour]

    fun addPoint(isFirst: Boolean, point: Offset) =
        if (isFirst) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)

    fun closePath() = path.close()

    fun fill(path: Path, alpha: Float = 1f, move: DrawTransform.() -> Unit = {}) =
        scope.withTransform(move) { drawPath(path, color, alpha.coerceIn(0f, 1f)) }

    fun dot(x: Float, y: Float, radius: Float = LINE / 2, alpha: Float = 1f) =
        scope.drawCircle(color, radius.coerceAtLeast(0f), Offset(x, y), alpha.coerceIn(0f, 1f))

    /** With round ends, like all lines of an icon. */
    fun line(from: Offset, to: Offset, width: Float = LINE, alpha: Float = 1f) =
        scope.drawLine(color, from, to, width, StrokeCap.Round, alpha = alpha.coerceIn(0f, 1f))

    fun ring(center: Offset, radius: Float, width: Float = LINE) =
        scope.drawCircle(color, radius, center, style = Stroke(width))

    fun lines(path: Path, width: Float = LINE, alpha: Float = 1f) =
        scope.drawPath(
            path = path,
            color = color,
            alpha = alpha.coerceIn(0f, 1f),
            style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

    // Where one can see it

    fun moved(move: DrawTransform.() -> Unit, block: () -> Unit) =
        scope.withTransform(move) { block() }

    fun inside(
        left: Float = -IconSize,
        top: Float = -IconSize,
        right: Float = 2 * IconSize,
        bottom: Float = 2 * IconSize,
        block: () -> Unit,
    ) {
        if (left < right && top < bottom) scope.clipRect(left, top, right, bottom) { block() }
    }

    fun inside(area: Path, block: () -> Unit) = scope.clipPath(area) { block() }

    fun outside(area: Path, block: () -> Unit) = scope.clipPath(area, ClipOp.Difference) { block() }

    // How it moves

    /** How much of the time between two moments has passed, from 0 to 1. */
    fun share(from: Float, to: Float, easing: Easing = FastOutSlowInEasing): Float =
        easing.transform(((time - from) / (to - from)).coerceIn(0f, 1f))

    /** From 0 to 1, a little too far and back, like something on a spring. */
    fun pop(at: Float): Float {
        val passed = time - at
        if (passed <= 0f) return 0f
        return 1f - exp(-9f * passed) * (cos(17.5f * passed) + 0.51f * sin(17.5f * passed))
    }

    /** From 0 to 1 at once, then back to 0 like something on a spring. */
    fun flick(at: Float = 0f, out: Float = 0.12f, stays: Float = 0f): Float =
        share(at, at + out, LinearOutSlowInEasing) - pop(at + out + stays)

    /** From 1 to 0 at once, then back to 1 like something on a spring. */
    fun again(at: Float): Float =
        1f - share(at, at + 0.07f, FastOutLinearInEasing) + pop(at + 0.07f)

    /** To and fro around 0, less and less. */
    fun sway(at: Float, perSecond: Float = 3.5f, calm: Float = 6f): Float {
        val passed = time - at
        if (passed <= 0f) return 0f
        return exp(-calm * passed) * sin(2 * PI.toFloat() * perSecond * passed)
    }

    /** From 0 to 1 and back. */
    fun bump(from: Float, to: Float): Float = sin(PI.toFloat() * share(from, to))

    /** From the ground up to 1 and down again, like a ball that jumps three times. */
    fun bounce(at: Float): Float {
        var start = at
        var length = 0.26f
        var height = 1f
        repeat(3) {
            val share = (time - start) / length
            if (share in 0f..1f) return height * 4 * share * (1 - share)
            start += length
            length *= 0.6f
            height *= 0.36f
        }
        return 0f
    }

    /** A bar that is written once more. */
    fun write(contour: Int, at: Float) {
        val bar = bounds(contour)
        val y = bar.center.y
        val start = Offset(bar.left + bar.height / 2, y)
        val end = Offset(bar.right - bar.height / 2, y)
        write(listOf(start, end), at, bar.height)
    }

    /** A line that goes away in front of the pen and comes back behind it. */
    fun write(line: List<Offset>, at: Float, width: Float = LINE) {
        val gone = share(at, at + 0.14f)
        val back = share(at + 0.1f, at + 0.3f)
        if (gone < 1f) lines(line.part(gone, 1f), width)
        if (back > 0f) lines(line.part(0f, back), width)
    }

    private fun add(points: FloatArray) {
        for (index in points.indices step 2) {
            addPoint(index == 0, Offset(points[index], points[index + 1]))
        }
        path.close()
    }
}

/** How thick the lines of an icon are. */
internal const val LINE = 92f

/** What of a line lies between two shares of its length. */
internal fun List<Offset>.part(from: Float, to: Float): Path {
    val lengths = zipWithNext { start, end -> (end - start).getDistance() }
    val start = from * lengths.sum()
    val end = to * lengths.sum()
    val path = Path()
    var passed = 0f
    lengths.forEachIndexed { index, length ->
        fun point(way: Float) =
            lerp(this[index], this[index + 1], ((way - passed) / length).coerceIn(0f, 1f))
        if (start <= passed + length && end >= passed) {
            if (path.isEmpty) point(start).let { path.moveTo(it.x, it.y) }
            point(end).let { path.lineTo(it.x, it.y) }
        }
        passed += length
    }
    return path
}

internal fun circle(center: Offset, radius: Float): Path =
    Path().apply { addOval(Rect(center, radius)) }
