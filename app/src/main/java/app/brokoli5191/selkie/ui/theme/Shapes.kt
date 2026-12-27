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

/**
 * Every corner in Selkie. Screens take their shapes from here and never name a corner size.
 *
 * Everything is round, with one exception: the thing on a screen that matters most has its upper
 * corner cut off, like the dog-ear on the icon of a file. More than one dog-ear in view is one too
 * many.
 *
 * What fills something round is less round than that, by the space between the two
 * ([SelkieShape.within]).
 */
object SelkieShapes {
    private val Full = CornerSize(50)
    private val Outer = CornerSize(28.dp)
    private val Inner = CornerSize(4.dp)
    private val Pressed = CornerSize(16.dp)

    /** Where two buttons meet that do different things. */
    private val Seam = CornerSize(8.dp)

    /** Thumbnails, covers and pictures that do not lie in a card. */
    val Media: CornerBasedShape = RoundedCornerShape(MediaCorner)

    /** A card or a panel that stands by itself, and a row that is chosen. */
    val Card: SelkieShape = SelkieShape(all = Outer)

    /** A card or a row while a finger is on it. */
    val CardPressed: SelkieShape = SelkieShape(all = CornerSize(20.dp))

    /** Something that fills a card, with [CardGap] around it. */
    val InCard: SelkieShape = Card.within(CardGap)

    /** A button that fills a card. */
    val ButtonInCard =
        ButtonShapes(shape = InCard, pressedShape = SelkieShape(all = CornerSize(12.dp)))

    /** Two buttons that fill a card from side to side and are hardly round where they meet. */
    val PairStart = pairShapes(SelkieShape(start = InCard.topStart, end = Seam))
    val PairEnd = pairShapes(SelkieShape(start = Seam, end = InCard.topStart))

    /** The same if they lie on top of each other. */
    val PairTop = pairShapes(SelkieShape(InCard.topStart, InCard.topStart, Seam, Seam))
    val PairBottom = pairShapes(SelkieShape(Seam, Seam, InCard.topStart, InCard.topStart))

    /** The more important one of the two on a page that has no [MainAction]. */
    val PairEndMain = withDogEar(PairEnd)
    val PairTopMain = withDogEar(PairTop)

    val Sheet: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    val Pill: CornerBasedShape = SelkieShape(all = Full)

    /** A place to write. */
    val Field: Shape = InCard

    /** A message that comes and goes at the lower end of a screen. */
    val Message: Shape = InCard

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

    /** A few buttons that belong together, of which one is chosen. */
    val Choice = ChoiceShapes(Full)

    /** The same if they fill a card. */
    val ChoiceInCard = ChoiceShapes(InCard.topStart)

    private val restingRows = groups { isFirst, isLast ->
        val top = if (isFirst) Outer else Inner
        val bottom = if (isLast) Outer else Inner
        SelkieShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
    }

    private val rows = restingRows.map {
        ListItemShapes(
            shape = it,
            selectedShape = Card,
            pressedShape = CardPressed,
            focusedShape = it,
            hoveredShape = it,
            draggedShape = Card,
        )
    }

    /** One of several rows that belong together: large corners outside, small ones inside. */
    fun row(index: Int, count: Int): ListItemShapes = rows[groupIndex(index, count)]

    /** The same for something that is not one of Material's list items. */
    fun restingRow(index: Int, count: Int): SelkieShape = restingRows[groupIndex(index, count)]

    private fun pairShapes(shape: SelkieShape) =
        ButtonShapes(shape, pressedShape = SelkieShape(all = CornerSize(12.dp)))

    private fun withDogEar(shapes: ButtonShapes) =
        ButtonShapes(
            shape = (shapes.shape as SelkieShape).withDogEar(CornerSize(16.dp)),
            pressedShape = (shapes.pressedShape as SelkieShape).withDogEar(CornerSize(12.dp)),
        )
}

/**
 * Buttons that belong together: hardly round where they meet, and the chosen one is round all over.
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

    private val sideBySideAccent = sideBySide.map(::withDogEar)
    private val stackedAccent = stacked.map(::withDogEar)

    /**
     * One of several buttons side by side.
     *
     * @param accent whether the chosen one gets the dog-ear, for screens without a main action
     */
    fun sideBySide(index: Int, count: Int, accent: Boolean = false): ToggleButtonShapes =
        (if (accent) sideBySideAccent else sideBySide)[groupIndex(index, count)]

    /** The same for buttons on top of each other. */
    fun stacked(index: Int, count: Int, accent: Boolean = false): ToggleButtonShapes =
        (if (accent) stackedAccent else stacked)[groupIndex(index, count)]

    private fun corner(isOutside: Boolean) = if (isOutside) outer else CornerSize(8.dp)

    private fun shapes(shape: SelkieShape) =
        ToggleButtonShapes(
            shape = shape,
            pressedShape = SelkieShape(all = CornerSize(12.dp)),
            checkedShape = SelkieShape(all = outer),
        )

    private fun withDogEar(shapes: ToggleButtonShapes) =
        ToggleButtonShapes(
            shape = shapes.shape,
            pressedShape = shapes.pressedShape,
            checkedShape = SelkieShape(all = outer, dogEar = CornerSize(14.dp)),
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

    /** The same shape, but the upper corner at the end is cut off. */
    fun withDogEar(size: CornerSize): SelkieShape =
        SelkieShape(topStart, size, bottomEnd, bottomStart, cut = 1f)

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
        val end: CornerBasedShape = other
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

    private data class Within(val outer: CornerSize, val gap: Dp) : CornerSize {
        override fun toPx(shapeSize: Size, density: Density): Float {
            val space = with(density) { gap.toPx() }
            val around = Size(shapeSize.width + 2 * space, shapeSize.height + 2 * space)
            return (outer.toPx(around, density) - space).coerceAtLeast(0f)
        }
    }

    private companion object {
        /** How far the handles of a curve reach so that it looks like a quarter of a circle. */
        const val ROUND = 0.5522848f
    }
}
