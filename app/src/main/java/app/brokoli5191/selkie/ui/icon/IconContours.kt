package app.brokoli5191.selkie.ui.icon

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.res.vectorResource
import kotlin.math.ceil
import kotlin.math.hypot

/** All places in an icon are those of its file, where it is this wide and high. */
internal const val IconSize = 960f

internal val Center = Offset(IconSize / 2, IconSize / 2)

/**
 * The lines around the parts of an icon, in the order of its file. Each is a closed polygon with so
 * many corners that it looks round, one after the other as x and y.
 */
internal class IconContours(val all: List<FloatArray>) {
    val bounds: List<Rect> = all.map { it.bounds() }

    companion object {
        private val known = mutableMapOf<Int, IconContours>()

        fun of(@DrawableRes icon: Int, context: Context): IconContours =
            known.getOrPut(icon) {
                val image = ImageVector.vectorResource(context.theme, context.resources, icon)
                check(image.viewportWidth == IconSize && image.viewportHeight == IconSize)
                IconContours(image.root.pathNodes().toContours())
            }
    }
}

private fun VectorNode.pathNodes(): List<PathNode> =
    when (this) {
        is VectorGroup -> flatMap { it.pathNodes() }
        is VectorPath -> pathData
    }

private fun List<PathNode>.toContours(): List<FloatArray> {
    val pen = Pen()
    for (node in this) {
        when (node) {
            is PathNode.MoveTo -> pen.moveTo(node.x, node.y)
            is PathNode.LineTo -> pen.lineTo(node.x, node.y)
            is PathNode.QuadTo -> pen.quadTo(node.x1, node.y1, node.x2, node.y2)
            PathNode.Close -> pen.close()
            else -> error("Material Symbols have no $node")
        }
    }
    return pen.contours()
}

private class Pen {
    private val done = mutableListOf<FloatArray>()
    private val points = mutableListOf<Float>()

    fun moveTo(x: Float, y: Float) {
        finish()
        points += x
        points += y
    }

    /** In short pieces, so that somebody can bend it. */
    fun lineTo(x: Float, y: Float) {
        val (fromX, fromY) = points.takeLast(2)
        val pieces = ceil(hypot(x - fromX, y - fromY) / 60f).toInt()
        for (piece in 1..pieces) {
            val share = piece / pieces.toFloat()
            points += fromX + (x - fromX) * share
            points += fromY + (y - fromY) * share
        }
    }

    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) {
        val (fromX, fromY) = points.takeLast(2)
        if (fromX == x2 && fromY == y2) return
        for (piece in 1..CURVE) {
            val share = piece / CURVE.toFloat()
            val rest = 1 - share
            points += rest * rest * fromX + 2 * rest * share * x1 + share * share * x2
            points += rest * rest * fromY + 2 * rest * share * y1 + share * share * y2
        }
    }

    fun close() = lineTo(points[0], points[1])

    fun contours(): List<FloatArray> {
        finish()
        return done
    }

    private fun finish() {
        if (points.isNotEmpty()) done += points.toFloatArray()
        points.clear()
    }

    private companion object {
        /** How many pieces make a curve that nobody can tell from a round one. */
        const val CURVE = 6
    }
}

/** The part of a contour between two heights. */
internal fun FloatArray.between(top: Float, bottom: Float): FloatArray = cut {
    it - top
}
    .cut { bottom - it }

/** What is left of a contour where a height has at least [inside] 0. */
private fun FloatArray.cut(inside: (y: Float) -> Float): FloatArray {
    val left = mutableListOf<Float>()
    for (index in indices step 2) {
        val x = this[index]
        val y = this[index + 1]
        val nextX = this[(index + 2) % size]
        val nextY = this[(index + 3) % size]
        val here = inside(y)
        val there = inside(nextY)
        if (here >= 0) {
            left += x
            left += y
        }
        if (here * there < 0) {
            val share = here / (here - there)
            left += x + (nextX - x) * share
            left += y + (nextY - y) * share
        }
    }
    return left.toFloatArray()
}

private fun FloatArray.bounds(): Rect {
    val xs = filterIndexed { index, _ -> index % 2 == 0 }
    val ys = filterIndexed { index, _ -> index % 2 == 1 }
    return Rect(xs.min(), ys.min(), xs.max(), ys.max())
}
