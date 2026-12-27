package app.brokoli5191.selkie.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ChipShapes
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.Shapes
import androidx.compose.material3.SplitButtonShapes
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** The shapes that Material components take by themselves. */
internal val MaterialShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        largeIncreased = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(28.dp),
        extraLargeIncreased = RoundedCornerShape(32.dp),
        extraExtraLarge = RoundedCornerShape(48.dp),
    )

/**
 * Every corner in Selkie. Screens take their shapes from here and never name a corner size.
 *
 * Nearly everything is round, with two exceptions. Pictures have crisp corners. And the one thing
 * on a screen that matters most has its upper corner cut off, like the dog-ear on the icon of a
 * file. More than one dog-ear in view is one too many.
 */
object SelkieShapes {
    private val Full = CornerSize(50)
    private val Outer = CornerSize(28.dp)
    private val Inner = CornerSize(4.dp)
    private val Pressed = CornerSize(16.dp)

    /** Thumbnails, covers and pictures. */
    val Media: Shape = RoundedCornerShape(2.dp)

    /** A card or a panel that stands by itself. */
    val Card: SelkieShape = SelkieShape(all = Outer)

    /** A card or a row while a finger is on it. */
    val CardPressed: SelkieShape = SelkieShape(all = CornerSize(20.dp))

    val Sheet: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    val Pill: CornerBasedShape = SelkieShape(all = Full)

    /** A place to write. */
    val Field: Shape = RoundedCornerShape(18.dp)

    /** Behind one of the things to choose from in a dialog, seen while a finger is on it. */
    val Option: Shape = RoundedCornerShape(12.dp)

    /** A filter above a list. */
    val Filter =
        ChipShapes(
            shape = RoundedCornerShape(50),
            selectedShape = RoundedCornerShape(50),
            pressedShape = RoundedCornerShape(8.dp),
        )

    /** The button for the main action of a screen. */
    val MainAction =
        ButtonShapes(
            shape = SelkieShape(all = Full, dogEar = CornerSize(20.dp)),
            pressedShape = SelkieShape(all = Pressed, dogEar = CornerSize(12.dp)),
        )

    /** Left part of a [MainAction] that is split in two. */
    val MainActionStart =
        SplitButtonShapes(
            shape = SelkieShape(start = Full, end = Inner),
            pressedShape = SelkieShape(start = Pressed, end = CornerSize(12.dp)),
            checkedShape = null,
        )

    /** Right part of a [MainAction] that is split in two. */
    val MainActionEnd =
        SplitButtonShapes(
            shape = SelkieShape(start = Inner, end = Full, dogEar = CornerSize(20.dp)),
            pressedShape =
                SelkieShape(start = CornerSize(12.dp), end = Pressed, dogEar = CornerSize(12.dp)),
            checkedShape = SelkieShape(all = Full),
        )

    private val connected = groups { isFirst, isLast ->
        val start = if (isFirst) Full else CornerSize(8.dp)
        val end = if (isLast) Full else CornerSize(8.dp)
        choice(SelkieShape(start = start, end = end))
    }

    private val stacked = groups { isFirst, isLast ->
        val top = if (isFirst) Full else CornerSize(8.dp)
        val bottom = if (isLast) Full else CornerSize(8.dp)
        choice(SelkieShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom))
    }

    private val connectedAccent = connected.map(::withDogEar)
    private val stackedAccent = stacked.map(::withDogEar)

    private fun choice(shape: SelkieShape) =
        ToggleButtonShapes(
            shape = shape,
            pressedShape = SelkieShape(all = CornerSize(12.dp)),
            checkedShape = SelkieShape(all = Full),
        )

    private fun withDogEar(shapes: ToggleButtonShapes) =
        ToggleButtonShapes(
            shape = shapes.shape,
            pressedShape = shapes.pressedShape,
            checkedShape = SelkieShape(all = Full, dogEar = CornerSize(14.dp)),
        )

    /**
     * One of several buttons side by side that belong together.
     *
     * @param accent whether the selected one gets the dog-ear, for screens without a main action
     */
    fun connected(index: Int, count: Int, accent: Boolean = false): ToggleButtonShapes =
        (if (accent) connectedAccent else connected)[groupIndex(index, count)]

    /** The same for buttons on top of each other. */
    fun stacked(index: Int, count: Int, accent: Boolean = false): ToggleButtonShapes =
        (if (accent) stackedAccent else stacked)[groupIndex(index, count)]

    private val restingRows = groups { isFirst, isLast ->
        val top = if (isFirst) Outer else Inner
        val bottom = if (isLast) Outer else Inner
        SelkieShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
    }

    private val rows = restingRows.map {
        ListItemShapes(
            shape = it,
            selectedShape = CardPressed,
            pressedShape = CardPressed,
            focusedShape = it,
            hoveredShape = it,
            draggedShape = CardPressed,
        )
    }

    /** One of several rows that belong together: large corners outside, small ones inside. */
    fun row(index: Int, count: Int): ListItemShapes = rows[groupIndex(index, count)]

    /** The same for something that is not one of Material's list items. */
    fun restingRow(index: Int, count: Int): SelkieShape = restingRows[groupIndex(index, count)]

    /** The same instances again and again, because components animate when they get a new one. */
    private fun <T> groups(shapes: (isFirst: Boolean, isLast: Boolean) -> T): List<T> =
        listOf(shapes(false, false), shapes(true, false), shapes(false, true), shapes(true, true))

    private fun groupIndex(index: Int, count: Int): Int =
        (if (index == 0) 1 else 0) + (if (index == count - 1) 2 else 0)
}

/**
 * Round corners, and the upper one at the end can be cut off instead: a dog-ear.
 *
 * Unlike the shapes of Compose, these change into each other smoothly, cut corners and round ones
 * alike, and they survive a spring that swings too far.
 *
 * @param cut 1 draws the upper corner at the end straight, 0 draws it round
 */
class SelkieShape
private constructor(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
    private val cut: Float,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {

    constructor(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ) : this(topStart, topEnd, bottomEnd, bottomStart, cut = 0f)

    constructor(
        all: CornerSize,
        dogEar: CornerSize? = null,
    ) : this(start = all, end = all, dogEar = dogEar)

    constructor(
        start: CornerSize,
        end: CornerSize,
        dogEar: CornerSize? = null,
    ) : this(start, dogEar ?: end, end, start, cut = if (dogEar == null) 0f else 1f)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val isLtr = layoutDirection == LayoutDirection.Ltr
        if (cut == 0f || topEnd == 0f) {
            return Outline.Rounded(
                RoundRect(
                    rect = size.toRect(),
                    topLeft = CornerRadius(if (isLtr) topStart else topEnd),
                    topRight = CornerRadius(if (isLtr) topEnd else topStart),
                    bottomRight = CornerRadius(if (isLtr) bottomEnd else bottomStart),
                    bottomLeft = CornerRadius(if (isLtr) bottomStart else bottomEnd),
                ),
            )
        }
        val (width, height) = size
        // Drawn for left to right, with x mirrored for the other direction.
        fun x(value: Float) = if (isLtr) value else width - value
        val path =
            Path().apply {
                moveTo(x(topStart), 0f)
                lineTo(x(width - topEnd), 0f)
                val pull = topEnd * ROUND * (1 - cut)
                cubicTo(
                    x(width - topEnd + pull),
                    0f,
                    x(width),
                    topEnd - pull,
                    x(width),
                    topEnd,
                )
                lineTo(x(width), height - bottomEnd)
                val end = bottomEnd * (1 - ROUND)
                cubicTo(
                    x(width),
                    height - end,
                    x(width - end),
                    height,
                    x(width - bottomEnd),
                    height,
                )
                lineTo(x(bottomStart), height)
                val start = bottomStart * (1 - ROUND)
                cubicTo(x(start), height, x(0f), height - start, x(0f), height - bottomStart)
                lineTo(x(0f), topStart)
                val top = topStart * (1 - ROUND)
                cubicTo(x(0f), top, x(top), 0f, x(topStart), 0f)
                close()
            }
        return Outline.Generic(path)
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): SelkieShape = SelkieShape(topStart, topEnd, bottomEnd, bottomStart, cut)

    override fun lerp(other: Any?, t: Float): Any? {
        if (other !is SelkieShape && other !is RoundedCornerShape) return null
        val end = other as CornerBasedShape
        val endCut = (other as? SelkieShape)?.cut ?: 0f
        return SelkieShape(
            topStart = Between(topStart, end.topStart, t),
            topEnd = Between(topEnd, end.topEnd, t),
            bottomEnd = Between(bottomEnd, end.bottomEnd, t),
            bottomStart = Between(bottomStart, end.bottomStart, t),
            cut = (cut + (endCut - cut) * t).coerceIn(0f, 1f),
        )
    }

    override fun equals(other: Any?): Boolean =
        other is SelkieShape &&
            topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart &&
            cut == other.cut

    override fun hashCode(): Int = listOf(topStart, topEnd, bottomEnd, bottomStart, cut).hashCode()

    override fun toString(): String =
        "SelkieShape($topStart, $topEnd, $bottomEnd, $bottomStart, cut = $cut)"

    /** A corner on its way from one size to another. A spring may overshoot, a corner may not. */
    private data class Between(val from: CornerSize, val to: CornerSize, val t: Float) :
        CornerSize {
        override fun toPx(shapeSize: Size, density: Density): Float {
            val start = from.toPx(shapeSize, density)
            return (start + (to.toPx(shapeSize, density) - start) * t).coerceAtLeast(0f)
        }
    }

    private companion object {
        /** How far the handles of a curve reach so that it looks like a quarter of a circle. */
        const val ROUND = 0.5522848f
    }
}
