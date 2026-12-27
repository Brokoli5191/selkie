package app.brokoli5191.selkie.ui.sheet

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.toMediaInfo
import app.brokoli5191.selkie.links.host
import app.brokoli5191.selkie.links.withoutScheme
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.message
import app.brokoli5191.selkie.ui.component.LengthLabel
import app.brokoli5191.selkie.ui.component.MediaPreview
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.experimental.Loading

/**
 * Begins with the bare link and grows as soon as there is more to see.
 *
 * @param isSettingUp whether it takes longer than usual because of the first start
 */
@Composable
internal fun LinkPreview(
    link: String,
    answer: Answer,
    onAskAgain: () -> Unit,
    modifier: Modifier = Modifier,
    isSettingUp: Boolean = false,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = answer,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec())
                .togetherWith(fadeOut(motion.fastEffectsSpec()))
                .using(SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() })
        },
        // The link stays where it is when the question begins.
        contentKey = { if (it == Answer.Loading) Answer.None::class else it::class },
    ) { shown ->
        when (shown) {
            Answer.None -> BareLink(link)
            Answer.Loading ->
                BareLink(
                    link = link,
                    work =
                        if (isSettingUp) R.string.welcome_setting_up
                        else R.string.status_fetching_video_info,
                )

            is Answer.Media ->
                MediaHeader(shown.info.toMediaInfo(), isSoundOnly = shown.info.isSoundOnly)

            is Answer.Playlist -> {
                val count = shown.playlist.entries.orEmpty().size
                MediaHeader(
                    info = shown.playlist.toMediaInfo(),
                    isSoundOnly = false,
                    label = pluralStringResource(R.plurals.video_count, count, count),
                )
            }

            is Answer.Failed ->
                Column {
                    BareLink(link)
                    Notice(
                        text = stringResource(shown.error.step.message),
                        icon = R.drawable.ic_error,
                        modifier = Modifier.padding(top = 12.dp),
                        kind = NoticeKind.Problem,
                        action = stringResource(R.string.try_again),
                        onAction = onAskAgain,
                    )
                }
        }
    }
}

/** @param work what is being done to find out more */
@Composable
private fun BareLink(link: String, @StringRes work: Int? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (work != null) Loading() else Icon(painterResource(R.drawable.ic_link), null)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(
                text = link.host,
                modifier = Modifier.semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = work?.let { stringResource(it) } ?: link.withoutScheme,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * A large picture above the title. A cover, no picture at all or one in a window that is not high
 * enough stands beside it instead.
 */
@Composable
private fun MediaHeader(info: MediaInfo, isSoundOnly: Boolean, label: String? = null) {
    val isLow = LocalWindowInfo.current.containerDpSize.height < 560.dp
    val isSmall = isSoundOnly || isLow || info.thumbnailUrl.isEmpty()
    val type = if (isSoundOnly) MediaType.Audio else MediaType.Video
    val picture: @Composable (Modifier) -> Unit = { modifier ->
        MediaPreview(info.thumbnailUrl.ifEmpty { null }, type, modifier) {
            LengthLabel(info.duration, Modifier.align(Alignment.BottomEnd))
        }
    }
    if (isSmall) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            picture(
                if (isSoundOnly) Modifier.size(104.dp)
                else Modifier.width(if (isLow) 152.dp else 104.dp).aspectRatio(16f / 9),
            )
            MediaTitle(info, label, Modifier.padding(start = 16.dp, end = 8.dp))
        }
    } else {
        Column {
            picture(Modifier.fillMaxWidth().aspectRatio(16f / 9))
            MediaTitle(info, label, Modifier.padding(start = 8.dp, top = 14.dp, end = 8.dp))
        }
    }
}

@Composable
private fun MediaTitle(info: MediaInfo, label: String?, modifier: Modifier) {
    Column(modifier) {
        Text(
            text = info.title,
            modifier = Modifier.semantics { heading() },
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        val source = listOf(info.uploader, info.webpageUrl.host).filter(String::isNotEmpty)
        Text(
            text = (source + listOfNotNull(label)).joinToString(),
            modifier = Modifier.padding(top = 2.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
