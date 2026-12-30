package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.text.lengthText
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.counting
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.inset
import app.brokoli5191.selkie.ui.theme.onVeil
import app.brokoli5191.selkie.ui.theme.veil
import coil3.compose.AsyncImage
import kotlin.math.roundToInt

/**
 * The picture of a video, a song or a post. An icon stands in for it until it is there. The size
 * comes from [modifier].
 *
 * @param picture an address, a file or anything else that Coil can load
 * @param shape something else if the picture lies in a card
 * @param overlay something on top of the picture, such as its length
 */
@Composable
fun MediaPreview(
    picture: Any?,
    type: MediaType?,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = SelkieShapes.Media,
    contentDescription: String? = null,
    overlay: @Composable PictureScope.() -> Unit = {},
) {
    Box(
        modifier.clip(shape).background(MaterialTheme.colorScheme.inset),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(type.icon),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AsyncImage(
            model = picture,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        PictureScope(this, shape).overlay()
    }
}

/** On top of a picture. */
class PictureScope internal constructor(box: BoxScope, internal val shape: CornerBasedShape) :
    BoxScope by box

/** How long a video is, in the lower corner of its picture. Nothing if nobody knows. */
@Composable
fun PictureScope.LengthLabel(seconds: Int?) {
    if (seconds == null || seconds <= 0) return
    val colors = MaterialTheme.colorScheme
    Text(
        text = lengthText(seconds),
        modifier =
            Modifier.align(Alignment.BottomEnd)
                .inCornerOf(shape)
                .background(colors.veil, SelkieShapes.Pill)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        color = colors.onVeil,
        style = MaterialTheme.typography.labelMedium.counting(),
    )
}

/**
 * A check mark in the middle of the picture, for a download that has just ended well.
 *
 * @param isHere it comes up with a small wave and leaves quietly
 */
@Composable
fun PictureScope.DoneMark(isHere: Boolean) {
    val motion = curves
    AnimatedVisibility(
        visible = isHere,
        modifier = Modifier.align(Alignment.Center),
        enter = scaleIn(LocalMotion.current.jumping()) + fadeIn(motion.fastEffectsSpec()),
        exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
    ) {
        val colors = MaterialTheme.colorScheme
        val hasWave = LocalMotion.current == Motion.Full
        val wave = remember { Animatable(if (hasWave) 0f else 1f) }
        LaunchedEffect(wave) { wave.animateTo(1f, tween(durationMillis = 700, easing = EaseOut)) }
        Box(
            modifier =
                Modifier.size(36.dp)
                    .drawBehind {
                        val share = wave.value
                        drawCircle(
                            color = colors.primary,
                            radius = size.minDimension * (0.5f + 0.6f * share),
                            alpha = 0.5f * (1f - share),
                        )
                    }
                    .background(colors.primary, SelkieShapes.Pill),
            contentAlignment = Alignment.Center,
        ) {
            LivelyIcon(
                icon = R.drawable.ic_check,
                interactions = null,
                modifier = Modifier.size(24.dp),
                tint = colors.onPrimary,
                isNew = true,
            )
        }
    }
}

/**
 * For something small and round in a corner of a [picture]. The space between the two is the same
 * all around, so the rounder the picture is, the farther away from its edges this is.
 */
internal fun Modifier.inCornerOf(picture: CornerBasedShape): Modifier =
    layout { content, constraints ->
        val mark = content.measure(constraints.copyMaxDimensions())
        val size = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val gap =
            (picture.bottomEnd.toPx(size, this) - minOf(mark.width, mark.height) / 2f)
                .coerceAtLeast(4.dp.toPx())
                .roundToInt()
        layout(mark.width + gap * 2, mark.height + gap * 2) { mark.place(gap, gap) }
    }

@get:DrawableRes
val MediaType?.icon: Int
    get() =
        when (this) {
            MediaType.Video -> R.drawable.ic_movie
            MediaType.Audio -> R.drawable.ic_music_note
            MediaType.Image -> R.drawable.ic_image
            null -> R.drawable.ic_link
        }
