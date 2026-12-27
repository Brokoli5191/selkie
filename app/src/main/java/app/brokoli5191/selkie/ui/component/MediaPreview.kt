package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.text.lengthText
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.counting
import app.brokoli5191.selkie.ui.theme.inset
import coil3.compose.AsyncImage
import java.io.File

/**
 * The picture of a video, a song or a post, always with crisp corners. An icon stands in for it
 * until it is there. The size comes from [modifier].
 *
 * @param picture an address, a file or anything else that Coil can load
 * @param overlay something on top of the picture, such as its length
 */
@Composable
fun MediaPreview(
    picture: Any?,
    type: MediaType?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        modifier.clip(SelkieShapes.Media).background(MaterialTheme.colorScheme.inset),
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
        overlay()
    }
}

/**
 * What stands for a download in a list. An image can speak for itself, and it is still there when
 * the website has forgotten the address of the preview.
 */
val HistoryEntry.picture: Any?
    get() {
        val image = files.firstOrNull { it.type == MediaType.Image }?.path
        return when {
            image == null -> thumbnailUrl.ifEmpty { null }
            image.startsWith("content:") -> image
            // Coil would take a text with a "#" in it for a link.
            else -> File(image)
        }
    }

/** How long a video is, on top of its picture. Nothing if nobody knows. */
@Composable
fun LengthLabel(seconds: Int?, modifier: Modifier = Modifier) {
    if (seconds == null || seconds <= 0) return
    val colors = MaterialTheme.colorScheme
    Text(
        text = lengthText(seconds),
        modifier =
            modifier
                .padding(6.dp)
                .background(colors.inverseSurface, SelkieShapes.Media)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        color = colors.inverseOnSurface,
        style = MaterialTheme.typography.labelMedium.counting(),
    )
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
