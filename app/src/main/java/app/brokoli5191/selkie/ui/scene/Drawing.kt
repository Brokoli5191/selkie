package app.brokoli5191.selkie.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

/**
 * A flat picture without colors of its own. Every shape has a [Role], and the theme says what color
 * that is.
 */
class Drawing internal constructor(val size: Size, internal val nodes: List<Node>) {
    internal sealed interface Node

    /** @param stroke null for a shape that is filled */
    internal class Shape(val path: Path, val role: Role, val stroke: Stroke?) : Node

    /**
     * Something that moves by itself or that the app can move.
     *
     * @param id what the app calls it, null if only the drawing moves it
     * @param time when it is there, null for always
     * @param reaction what it does when somebody taps the picture, null for nothing
     */
    internal class Part(
        val id: String?,
        val movements: List<Movement>,
        val time: TimeOfDay?,
        val reaction: Reaction?,
        val nodes: List<Node>,
    ) : Node {
        val center: Offset = nodes.bounds().center
    }

    /** What the app can move. */
    val parts: Set<String> = buildSet { nodes.collectParts(this) }
}

/** A drawing is the same by day and by night, but there are no stars in the light theme. */
internal enum class TimeOfDay {
    Day,
    Night;

    /**
     * How large something is that belongs to this time. What belongs to the other one goes before
     * it comes, because the same bird is often there twice, awake and asleep.
     */
    fun presence(night: Float): Float = smooth(if (this == Night) 2 * night - 1 else 1 - 2 * night)
}

private fun List<Drawing.Node>.collectParts(ids: MutableSet<String>) {
    forEach { node ->
        if (node is Drawing.Part) {
            node.id?.let(ids::add)
            node.nodes.collectParts(ids)
        }
    }
}

private fun List<Drawing.Node>.bounds(): Rect =
    map { node ->
        when (node) {
            is Drawing.Shape -> node.path.getBounds()
            is Drawing.Part -> node.nodes.bounds()
        }
    }
        .reduceOrNull { all, next ->
            Rect(
                left = minOf(all.left, next.left),
                top = minOf(all.top, next.top),
                right = maxOf(all.right, next.right),
                bottom = maxOf(all.bottom, next.bottom),
            )
        } ?: Rect.Zero

/**
 * Where a part of a drawing is, compared with how it is drawn. All lengths are in the units of the
 * drawing.
 */
class PartMove internal constructor() {
    var x = 0f
    var y = 0f

    /** In degrees. */
    var rotation = 0f
    var scaleX = 1f
    var scaleY = 1f

    /** The point that stays where it is when the part turns or gets another size. */
    var pivot = Offset.Zero

    /** How far the night has come: 0 in the light theme, 1 in the dark one. */
    var night = 0f
        internal set

    var scale: Float
        get() = scaleX
        set(value) {
            scaleX = value
            scaleY = value
        }

    /** Several things can change its size at the same time. */
    internal fun grow(shareX: Float, shareY: Float = shareX) {
        scaleX *= shareX
        scaleY *= shareY
    }

    internal fun reset(pivot: Offset) {
        x = 0f
        y = 0f
        rotation = 0f
        scale = 1f
        this.pivot = pivot
    }

    internal val isGone: Boolean
        get() = scaleX <= 0f || scaleY <= 0f
}

internal class DrawingPainter(private val drawing: Drawing) {
    // Every part needs these in every frame, so they are not made anew.
    private val fromApp = PartMove()
    private val byItself = PartMove()

    /**
     * Draws the picture as wide as it is in its own units.
     *
     * @param clock how long the picture has been moving. At 0 it is as it was drawn.
     * @param hop where those are that jump when somebody taps the picture
     * @param move where the app wants a part to be
     */
    fun DrawScope.draw(
        colors: SceneColors,
        clock: Clock,
        hop: HopMove,
        move: PartMove.(part: String) -> Unit,
    ) = drawNodes(drawing.nodes, colors, clock, hop, move)

    private fun DrawScope.drawNodes(
        nodes: List<Drawing.Node>,
        colors: SceneColors,
        clock: Clock,
        hop: HopMove,
        move: PartMove.(part: String) -> Unit,
    ) {
        for (node in nodes) {
            when (node) {
                is Drawing.Shape -> drawShape(node, colors)
                is Drawing.Part -> drawPart(node, colors, clock, hop, move)
            }
        }
    }

    private fun DrawScope.drawShape(shape: Drawing.Shape, colors: SceneColors) {
        val color = colors[shape.role]
        if (shape.stroke == null) drawPath(shape.path, color)
        else drawPath(shape.path, color, style = shape.stroke)
    }

    private fun DrawScope.drawPart(
        part: Drawing.Part,
        colors: SceneColors,
        clock: Clock,
        hop: HopMove,
        move: PartMove.(part: String) -> Unit,
    ) {
        fromApp.reset(part.center)
        fromApp.night = colors.night
        part.id?.let { fromApp.move(it) }
        part.time?.let { fromApp.grow(it.presence(colors.night)) }
        part.reaction?.move(fromApp, clock, hop)
        if (fromApp.isGone) return
        var isGone = false
        withTransform({
            apply(fromApp)
            for (movement in part.movements) {
                byItself.reset(part.center)
                movement.move(byItself, clock)
                isGone = isGone || byItself.isGone
                if (!isGone) apply(byItself)
            }
        }) {
            if (!isGone) drawNodes(part.nodes, colors, clock, hop, move)
        }
    }

    private fun DrawTransform.apply(move: PartMove) {
        if (move.x != 0f || move.y != 0f) translate(move.x, move.y)
        if (move.rotation != 0f) rotate(move.rotation, move.pivot)
        if (move.scaleX != 1f || move.scaleY != 1f) scale(move.scaleX, move.scaleY, move.pivot)
    }
}
