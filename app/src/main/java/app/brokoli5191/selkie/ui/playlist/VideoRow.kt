package app.brokoli5191.selkie.ui.playlist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.component.LengthLabel
import app.brokoli5191.selkie.ui.component.MediaPreview
import app.brokoli5191.selkie.ui.component.PictureGap
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.SmallPicture
import app.brokoli5191.selkie.ui.component.isNarrow
import app.brokoli5191.selkie.ui.text.joined
import app.brokoli5191.selkie.ui.text.lengthText
import app.brokoli5191.selkie.ui.text.numberText
import app.brokoli5191.selkie.ui.theme.counting
import app.brokoli5191.selkie.ui.theme.hasLargeText
import app.brokoli5191.selkie.ui.theme.off

internal val PictureWidth = 96.dp

/**
 * One video of a playlist. Its title stands there completely, however long it is.
 *
 * Unlike other rows it keeps its look when it is chosen. Often all of them are, and then the page
 * would be nothing but color.
 */
@Composable
internal fun RowPlace.VideoRow(
    video: ListedVideo,
    isChosen: Boolean,
    isSaved: Boolean,
    onToggle: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val hasLargeText = hasLargeText
    // Beside a picture there would only be room for one word per line.
    val isStacked = isNarrow
    val isAvailable = video.loss == null
    val details =
        listOfNotNull(
            // It would hide the whole picture.
            video.length?.takeIf { hasLargeText }?.let { lengthText(it) },
            video.uploader,
        )
    val lines =
        listOfNotNull(
            details.joined().ifEmpty { null },
            if (isSaved) stringResource(R.string.already_saved) else null,
        )
    val picture: @Composable () -> Unit = {
        MediaPreview(
            picture = video.picture,
            type = MediaType.Video,
            modifier = Modifier.width(PictureWidth).aspectRatio(16f / 9),
            shape = SmallPicture,
        ) {
            if (!hasLargeText) LengthLabel(video.length)
        }
    }
    SegmentedListItem(
        checked = isChosen,
        onCheckedChange = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onToggle()
        },
        shapes = remember(shapes) { shapes.copy(selectedShape = shapes.shape) },
        enabled = isAvailable,
        leadingContent = if (isStacked) null else picture,
        trailingContent = { Checkbox(isChosen, onCheckedChange = null, enabled = isAvailable) },
        overlineContent = {
            Text(
                text = numberText(video.position),
                style = MaterialTheme.typography.labelMedium.counting(),
            )
        },
        supportingContent = if (lines.isEmpty()) null else ({ Text(lines.joinToString("\n")) }),
        verticalAlignment = Alignment.CenterVertically,
        colors =
            ListItemDefaults.segmentedColors(
                containerColor = color,
                disabledContainerColor = color,
                disabledContentColor = MaterialTheme.colorScheme.off,
                disabledOverlineContentColor = MaterialTheme.colorScheme.off,
                disabledSupportingContentColor = MaterialTheme.colorScheme.off,
                selectedContainerColor = color,
                selectedContentColor = MaterialTheme.colorScheme.onSurface,
            ),
        contentPadding =
            PaddingValues(start = PictureGap, top = PictureGap, end = 20.dp, bottom = PictureGap),
    ) {
        Column {
            if (isStacked) Column(Modifier.padding(top = 4.dp, bottom = 8.dp)) { picture() }
            Text(titleOf(video))
        }
    }
}

@Composable
private fun titleOf(video: ListedVideo): String =
    when (video.loss) {
        Loss.Private -> stringResource(R.string.playlist_private_video)
        Loss.Deleted -> stringResource(R.string.playlist_deleted_video)
        Loss.Unknown -> stringResource(R.string.unavailable)
        null -> video.title ?: stringResource(R.string.playlist_video_without_title, video.position)
    }
