package app.brokoli5191.selkie.ui.format

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.download.toMediaInfo
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.LengthLabel
import app.brokoli5191.selkie.ui.component.MediaPreview
import app.brokoli5191.selkie.ui.component.TextDialog
import app.brokoli5191.selkie.ui.component.isNarrow
import app.brokoli5191.selkie.ui.theme.SelkieShapes

/** What the page is about. Large letters and narrow windows get the picture above the title. */
@Composable
internal fun FormatHeader(
    info: VideoInfo,
    title: String,
    onRename: () -> Unit,
    onOpenPicture: (address: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val media = remember(info) { info.toMediaInfo() }
    if (isNarrow) {
        Column(modifier.padding(start = 8.dp, bottom = 16.dp)) {
            Picture(media, info.isSoundOnly, onOpenPicture)
            Title(title, media.uploader, onRename, Modifier.padding(top = 12.dp))
        }
    } else {
        Row(
            modifier = modifier.padding(start = 8.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picture(media, info.isSoundOnly, onOpenPicture)
            Title(title, media.uploader, onRename, Modifier.padding(start = 14.dp))
        }
    }
}

@Composable
private fun Picture(media: MediaInfo, isSoundOnly: Boolean, onOpen: (address: String) -> Unit) {
    val address = media.thumbnailUrl
    val shape =
        when {
            !isSoundOnly -> Modifier.width(128.dp).aspectRatio(16f / 9)
            // Above the title is space, and the length of an audiobook needs it in large letters.
            isNarrow -> Modifier.size(128.dp)
            else -> Modifier.size(88.dp)
        }
    MediaPreview(
        picture = address.ifEmpty { null },
        type = if (isSoundOnly) MediaType.Audio else MediaType.Video,
        modifier =
            if (address.isEmpty()) shape
            else shape.clip(SelkieShapes.Media).clickable(role = Role.Button) { onOpen(address) },
        contentDescription =
            if (address.isEmpty()) null else stringResource(R.string.format_open_picture),
    ) {
        LengthLabel(media.duration)
    }
}

@Composable
private fun Title(title: String, uploader: String, onRename: () -> Unit, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            if (uploader.isNotEmpty()) {
                Text(
                    text = uploader,
                    modifier = Modifier.padding(top = 2.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        // The pencil lines up with the rows below, not the space around it.
        IconAction(
            icon = R.drawable.ic_edit,
            label = stringResource(R.string.rename),
            onClick = onRename,
            modifier = Modifier.offset(x = 4.dp),
        )
    }
}

/** @param title what was typed before, or nothing if it still is the original one */
@Composable
internal fun TitleDialog(
    info: VideoInfo,
    title: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    TextDialog(
        title = stringResource(R.string.rename),
        value = title.ifEmpty { info.title },
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        placeholder = info.title,
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
    )
}
