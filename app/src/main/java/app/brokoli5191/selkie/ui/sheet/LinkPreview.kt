package app.brokoli5191.selkie.ui.sheet

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.updateTransition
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.toMediaInfo
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.links.forDisplay
import app.brokoli5191.selkie.links.host
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.updateText
import app.brokoli5191.selkie.ui.component.Exchange
import app.brokoli5191.selkie.ui.component.LengthLabel
import app.brokoli5191.selkie.ui.component.MediaPreview
import app.brokoli5191.selkie.ui.component.Succession
import app.brokoli5191.selkie.ui.component.announced
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.component.heightMotion
import app.brokoli5191.selkie.ui.component.isLow
import app.brokoli5191.selkie.ui.component.isNarrow
import app.brokoli5191.selkie.ui.details.ErrorNotice
import app.brokoli5191.selkie.ui.text.joined
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.hasLargeText
import kotlin.math.roundToInt

/**
 * Begins with the bare link and grows as soon as there is more to see.
 *
 * @param onFix does what helps against an error, null if the main button does that
 * @param isOffline whether the answer failed because the phone has no connection
 * @param isSettingUp whether it takes longer than usual because of the first start
 */
@Composable
internal fun LinkPreview(
    link: String,
    answer: Answer,
    onFix: ((Remedy) -> Unit)?,
    modifier: Modifier = Modifier,
    isOffline: Boolean = false,
    isSettingUp: Boolean = false,
) {
    val motion = curves
    val height = heightMotion<IntSize>()
    val change = updateTransition(answer)
    val hasArrived = change.currentState == answer
    change.AnimatedContent(
        // Until there is an answer, only the line about the work speaks.
        modifier =
            modifier
                .fillMaxWidth()
                .announced(hasArrived && answer != Answer.None && !answer.isOnItsWay),
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec())
                .togetherWith(fadeOut(motion.fastEffectsSpec()))
                // The picture comes out from behind what is below it.
                .using(SizeTransform { _, _ -> height })
        },
        // The link stays where it is when the question begins.
        contentKey = { if (it.isOnItsWay) Answer.None::class else it::class },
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

            is Answer.Updating -> BareLink(link, updateText(shown.error, shown.isWaiting))
            is Answer.Media -> {
                val type = if (shown.info.isSoundOnly) MediaType.Audio else MediaType.Video
                MediaHeader(shown.info.toMediaInfo(), type)
            }

            is Answer.Playlist -> {
                val videos = shown.playlist
                val count = if (videos.isPost) videos.count else videos.entries.orEmpty().size
                MediaHeader(
                    info = videos.toMediaInfo(),
                    type = MediaType.Video,
                    label = pluralStringResource(R.plurals.video_count, count, count),
                )
            }

            is Answer.Images -> MediaHeader(shown.post.toMediaInfo(), MediaType.Image)

            is Answer.Failed ->
                Column {
                    BareLink(link)
                    ErrorNotice(
                        error = shown.error,
                        details = shown.details,
                        isNewest = shown.isNewest,
                        onFix = onFix,
                        modifier = Modifier.padding(top = 12.dp),
                        isOffline = isOffline,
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
            Exchange(work != null) { isWorking ->
                if (isWorking) Loading() else Icon(painterResource(R.drawable.ic_link), null)
            }
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(
                text = link.host,
                modifier = Modifier.semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge,
            )
            Succession(work) {
                Text(
                    text = it?.let { stringResource(it) } ?: link.forDisplay,
                    modifier = Modifier.announced(it != null),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (it == null) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/**
 * A large picture above the title. A cover, no picture at all or one in a window that is not high
 * enough is small and stands beside it, if the title has enough space there.
 *
 * @param ratio how much wider than high the large picture is
 */
@Composable
internal fun MediaHeader(
    info: MediaInfo,
    type: MediaType,
    label: String? = null,
    ratio: Float = 16f / 9,
) {
    val isSmall = type == MediaType.Audio || isLow || info.thumbnailUrl.isEmpty()
    val picture: @Composable (Modifier) -> Unit = { modifier ->
        MediaPreview(info.thumbnailUrl.ifEmpty { null }, type, modifier) {
            LengthLabel(info.duration)
        }
    }
    val highest = LocalWindowInfo.current.containerDpSize.height / 2
    val size =
        when {
            !isSmall -> Modifier.asWideAsPossible(ratio, highest)
            type == MediaType.Audio -> Modifier.size(104.dp)
            else -> Modifier.width(if (isLow) 152.dp else 104.dp).aspectRatio(16f / 9)
        }
    if (isSmall && !isNarrow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            picture(size)
            MediaTitle(info, label, Modifier.padding(start = 16.dp, end = 8.dp))
        }
    } else {
        Column {
            picture(size)
            MediaTitle(info, label, Modifier.padding(start = 8.dp, top = 14.dp, end = 8.dp))
        }
    }
}

/** The height follows from the [ratio], but on a tablet there must be room for more than that. */
private fun Modifier.asWideAsPossible(ratio: Float, highest: Dp) = layout { content, constraints ->
    val width = constraints.maxWidth
    val height = (width / ratio).roundToInt().coerceAtMost(highest.roundToPx())
    val picture = content.measure(Constraints.fixed(width, height))
    layout(width, height) { picture.place(0, 0) }
}

@Composable
internal fun MediaTitle(info: MediaInfo, label: String?, modifier: Modifier) {
    Column(modifier) {
        Text(
            text = info.title,
            modifier = Modifier.semantics { heading() },
            maxLines = if (hasLargeText) 5 else 3,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        val source = listOf(info.uploader, info.webpageUrl.host).filter(String::isNotEmpty)
        Text(
            text = (source + listOfNotNull(label)).joined(),
            modifier = Modifier.padding(top = 2.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
