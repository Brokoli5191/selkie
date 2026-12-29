package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.theme.SelkieShape
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.hasLargeText

/**
 * A download in a list: its picture, its title and what else there is to say about it.
 *
 * @param picture the same as for [MediaPreview]
 * @param trailing something as large as an [IconAction]
 * @param isGone whether its file does not exist any more. Then the picture is only a memory
 * @param pictureModifier what the picture does apart from its size
 * @param overlay something on top of the picture
 * @param details below the title
 */
@Composable
fun MediaRow(
    title: String,
    picture: Any?,
    type: MediaType?,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    isGone: Boolean = false,
    pictureModifier: Modifier = Modifier,
    overlay: @Composable PictureScope.() -> Unit = {},
    details: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier =
            modifier.padding(start = PictureGap, top = PictureGap, end = 4.dp, bottom = PictureGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaPreview(
            picture = picture,
            type = type,
            modifier =
                pictureModifier.width(smallPictureWidth()).aspectRatio(16f / 9).faded(isGone),
            shape = SmallPicture,
            overlay = overlay,
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            MediaTitle(title)
            details()
        }
        trailing()
    }
}

/** Like an old photograph as long as [isGone]. The color comes back together with the file. */
@Composable
private fun Modifier.faded(isGone: Boolean): Modifier {
    val share by animateFloatAsState(if (isGone) 1f else 0f, curves.slowEffectsSpec())
    if (share == 0f) return this
    return graphicsLayer {
        alpha = 1 - 0.45f * share
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1 - share) })
    }
}

@Composable
fun MediaTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier,
        // The same words need twice as many lines in large letters.
        maxLines = if (hasLargeText) 4 else 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** Between the edge of a card and a small picture in it. */
internal val PictureGap = 14.dp

/** A picture beside a title, in a card. */
internal val SmallPicture: SelkieShape = SelkieShapes.Card.within(PictureGap)

/** Of a picture beside a title. In a narrow window the title needs the space more. */
@Composable fun smallPictureWidth(): Dp = if (isNarrow) 72.dp else 104.dp

/** Whether a large picture and a title beside it leave each other too little space. */
val isNarrow: Boolean
    @Composable
    @ReadOnlyComposable
    get() = hasLargeText || LocalWindowInfo.current.containerDpSize.width < 340.dp

/** Whether a large picture would leave hardly anything else in view, as on a phone on its side. */
val isLow: Boolean
    @Composable @ReadOnlyComposable get() = LocalWindowInfo.current.containerDpSize.height < 600.dp
