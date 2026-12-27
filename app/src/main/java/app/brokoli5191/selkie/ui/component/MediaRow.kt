package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.media.MediaType

/**
 * A download in a list: its picture, its title and what else there is to say about it.
 *
 * @param picture the address of the picture, empty if there is none
 * @param trailing something as large as an [IconAction]
 * @param pictureModifier what the picture does apart from its size
 * @param details below the title
 */
@Composable
fun MediaRow(
    title: String,
    picture: String,
    type: MediaType?,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    pictureModifier: Modifier = Modifier,
    details: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier = modifier.padding(start = 14.dp, top = 14.dp, end = 4.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaPreview(
            picture = picture.ifEmpty { null },
            type = type,
            modifier = pictureModifier.width(smallPictureWidth()).aspectRatio(16f / 9),
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            MediaTitle(title)
            details()
        }
        trailing()
    }
}

@Composable
fun MediaTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier,
        // The same words need twice as many lines in large letters.
        maxLines = if (LocalDensity.current.fontScale > 1.3f) 4 else 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** Of a picture beside a title. Large letters need the space more than the picture does. */
@Composable
fun smallPictureWidth(): Dp = if (LocalDensity.current.fontScale > 1.5f) 72.dp else 104.dp
