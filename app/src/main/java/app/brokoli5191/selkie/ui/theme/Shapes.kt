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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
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

/** The space around something that fills a card, such as a picture. */
val CardGap = 8.dp

/** The space between things that belong together, such as the rows of a group. */
val RowGap = 4.dp

/**
 * Every corner in Selkie. Screens take their shapes from here and never name a corner size.
 *
 * Everything is round. What fills something round is less round than that, by the space between the
 * two ([SelkieShape.within]).
 */
object SelkieShapes {
    private val Full = CornerSize(50)
    private val Outer = CornerSize(28.dp)

    /** Where two rows meet. They lie next to each other like pebbles, without a sharp edge. */
    private val Inner = CornerSize(20.dp)

    private val Pressed = CornerSize(16.dp)

    /** Thumbnails, covers and pictures that do not lie in a card. */
    val Media: CornerBasedShape = RoundedCornerShape(MediaCorner)

    /** A card or a panel that stands by itself, and a row that is chosen. */
    val Card: SelkieShape = SelkieShape(all = Outer)

    /** A card or a row while a finger is on it. */
    val CardPressed: SelkieShape = SelkieShape(all = Pressed)

    /** Something that fills a card, with [CardGap] around it. */
    val InCard: SelkieShape = Card.within(CardGap)

    /** One of several tiles in a card while a finger is on it. */
    val TilePressed: SelkieShape = SelkieShape(all = CornerSize(12.dp))

    /** A button that fills a card. */
    val ButtonInCard =
        ButtonShapes(shape = InCard, pressedShape = SelkieShape(all = CornerSize(12.dp)))

    /** Two buttons that belong together. */
    val Pair = PairShapes(Full)

    /** The same if they fill a card. */
    val PairInCard = PairShapes(InCard.topStart)

    val Sheet: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    /**
     * A page on its way in or out. Where it lies still, the window gives it its corners.
     *
     * @param lift how far it is from its place, everything above 1 is far enough
     */
    fun page(lift: Float): Shape = RoundedCornerShape(28.dp * lift.coerceIn(0f, 1f))

    val Pill: SelkieShape = SelkieShape(all = Full)

    /** A place to write. */
    val Field: Shape = InCard

    /** A message that comes and goes at the lower end of a screen. */
    val Message: Shape = InCard

    /** Behind one of the things to choose from in a dialog, seen while a finger is on it. */
    val Option: Shape = RoundedCornerShape(16.dp)

    /** A filter above a list. */
    val Filter =
        ChipShapes(
            shape = RoundedCornerShape(50),
            selectedShape = RoundedCornerShape(50),
            pressedShape = RoundedCornerShape(12.dp),
        )

    /** The button for the main action of a screen. */
    val MainAction =
        ButtonShapes(
            shape = SelkieShape(all = Full),
            pressedShape = SelkieShape(all = Pressed),
        )

    /** The round button beside a [MainAction] for other ways to do the same. */
    val MoreActions =
        SplitButtonShapes(
            shape = SelkieShape(all = Full),
            pressedShape = SelkieShape(all = Pressed),
            checkedShape = SelkieShape(all = CornerSize(20.dp)),
        )

    /** A few buttons that belong together, of which one is chosen. */
    val Choice = ChoiceShapes(Full)

    /** The same if they fill a card. */
    val ChoiceInCard = ChoiceShapes(InCard.topStart)

    private val rows = groups { isFirst, isLast ->
        val top = if (isFirst) Outer else Inner
        val bottom = if (isLast) Outer else Inner
        RowShapes(
            resting =
                SelkieShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom),
            chosen = Card,
            pressed = CardPressed,
        )
    }

    /** One of several rows that belong together: rounder outside than inside. */
    fun row(index: Int, count: Int): RowShapes = rows[groupIndex(index, count)]
}

/** @param pressed while a finger is on the row */
class RowShapes
internal constructor(
    val resting: SelkieShape,
    val chosen: SelkieShape,
    val pressed: SelkieShape,
) {
    /** Material cuts the light below a finger to these. */
    internal val changing = forMaterial(chosen)

    /** The same for a row that looks like the others when it is chosen. */
    internal val plain = forMaterial(resting)

    private fun forMaterial(chosen: SelkieShape) =
        ListItemShapes(
            shape = resting,
            selectedShape = chosen,
            pressedShape = pressed,
            focusedShape = resting,
            hoveredShape = resting,
            draggedShape = chosen,
        )
}

/** Two buttons that are less round where they meet. */
class PairShapes internal constructor(outer: CornerSize) {
    private val seam = CornerSize(16.dp)

    val start = shapes(SelkieShape(start = outer, end = seam))
    val end = shapes(SelkieShape(start = seam, end = outer))

    /** If they lie on top of each other. */
    val top = shapes(SelkieShape(outer, outer, seam, seam))
    val bottom = shapes(SelkieShape(seam, seam, outer, outer))

    private fun shapes(shape: SelkieShape) =
        ButtonShapes(shape, pressedShape = SelkieShape(all = CornerSize(12.dp)))
}

/**
 * Buttons that belong together: less round where they meet, and the chosen one is round all over.
 *
 * @param outer the corners of all of them together
 */
class ChoiceShapes internal constructor(private val outer: CornerSize) {
    private val sideBySide = groups { isFirst, isLast ->
        shapes(SelkieShape(start = corner(isFirst), end = corner(isLast)))
    }

    private val stacked = groups { isFirst, isLast ->
        val top = corner(isFirst)
        val bottom = corner(isLast)
        shapes(SelkieShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom))
    }

    /** One of several buttons side by side. */
    fun sideBySide(index: Int, count: Int): ToggleButtonShapes =
        sideBySide[groupIndex(index, count)]

    /** The same for buttons on top of each other. */
    fun stacked(index: Int, count: Int): ToggleButtonShapes = stacked[groupIndex(index, count)]

    private fun corner(isOutside: Boolean) = if (isOutside) outer else CornerSize(16.dp)

    private fun shapes(shape: SelkieShape) =
        ToggleButtonShapes(
            shape = shape,
            pressedShape = SelkieShape(all = CornerSize(12.dp)),
            checkedShape = SelkieShape(all = outer),
        )
}

/** The same instances again and again, because components animate when they get a new one. */
private fun <T> groups(shapes: (isFirst: Boolean, isLast: Boolean) -> T): List<T> =
    listOf(shapes(false, false), shapes(true, false), shapes(false, true), shapes(true, true))

private fun groupIndex(index: Int, count: Int): Int =
    (if (index == 0) 1 else 0) + (if (index == count - 1) 2 else 0)

/**
 * Grows with the picture, so that a small one is not a pill and a large one does not look sharp.
 */
private data object MediaCorner : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float =
        with(density) { (8.dp.toPx() + shapeSize.minDimension / 10).coerceAtMost(28.dp.toPx()) }
}

/**
 * Round corners. Unlike the shapes of Compose, these survive a spring that swings too far, and they
 * know what fits into them.
 */
class SelkieShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {

    constructor(all: CornerSize) : this(start = all, end = all)

    constructor(start: CornerSize, end: CornerSize) : this(start, end, end, start)

    /**
     * For something that lies in this shape with a space of [gap] around it. The corners of both
     * then have the same centers. With equal corners the space would get wider in the bend.
     */
    fun within(gap: Dp): SelkieShape =
        SelkieShape(
            topStart = Within(topStart, gap),
            topEnd = Within(topEnd, gap),
            bottomEnd = Within(bottomEnd, gap),
            bottomStart = Within(bottomStart, gap),
        )

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val isLtr = layoutDirection == LayoutDirection.Ltr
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

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): SelkieShape = SelkieShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun lerp(other: Any?, t: Float): Any? {
        if (other !is SelkieShape && other !is RoundedCornerShape) return null
        val end: CornerBasedShape = other
        return SelkieShape(
            topStart = Between(topStart, end.topStart, t),
            topEnd = Between(topEnd, end.topEnd, t),
            bottomEnd = Between(bottomEnd, end.bottomEnd, t),
            bottomStart = Between(bottomStart, end.bottomStart, t),
        )
    }

    override fun equals(other: Any?): Boolean =
        other is SelkieShape &&
            topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart

    override fun hashCode(): Int = listOf(topStart, topEnd, bottomEnd, bottomStart).hashCode()

    override fun toString(): String = "SelkieShape($topStart, $topEnd, $bottomEnd, $bottomStart)"

    /** A corner on its way from one size to another. A spring may overshoot, a corner may not. */
    private data class Between(val from: CornerSize, val to: CornerSize, val t: Float) :
        CornerSize {
        override fun toPx(shapeSize: Size, density: Density): Float {
            val start = from.toPx(shapeSize, density)
            return (start + (to.toPx(shapeSize, density) - start) * t).coerceAtLeast(0f)
        }
    }

    private data class Within(val outer: CornerSize, val gap: Dp) : CornerSize {
        override fun toPx(shapeSize: Size, density: Density): Float {
            val space = with(density) { gap.toPx() }
            val around = Size(shapeSize.width + 2 * space, shapeSize.height + 2 * space)
            return (outer.toPx(around, density) - space).coerceAtLeast(0f)
        }
    }
}
