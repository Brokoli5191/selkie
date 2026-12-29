package app.brokoli5191.selkie.ui.format

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberRangeSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.VideoClip
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.Taps
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.text.lengthText
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.counting
import app.brokoli5191.selkie.ui.theme.inset

/**
 * What few people need: only a part of the video, one file per chapter, and the way around the
 * website.
 *
 * @param addresses where the chosen formats are
 */
internal fun LazyListScope.moreRows(
    info: VideoInfo,
    draft: FormatDraft,
    onChange: (FormatDraft) -> Unit,
    onEnterTimes: (FormatDialog) -> Unit,
    addresses: List<String>,
    onShare: (String) -> Unit,
) {
    val length = info.length
    val chapters = info.chapters.orEmpty().size
    val canBeCut = length > 1
    val canBeSplit = chapters > 1
    if (!canBeCut && !canBeSplit && addresses.isEmpty()) return
    groupHeading(R.string.more_options)
    group {
        if (canBeCut) {
            row(key = "part") {
                PartRow(draft, length) {
                    onChange(draft.copy(clip = if (it) VideoClip(0, length) else null))
                }
            }
        }
        draft.clip?.let { clip ->
            row(key = "clip") {
                ClipRow(clip, length, { onChange(draft.copy(clip = it)) }, onEnterTimes)
            }
        }
        if (canBeSplit) {
            row(key = "chapters") {
                ChapterRow(draft, chapters) { onChange(draft.copy(splitsChapters = it)) }
            }
        }
        if (addresses.isNotEmpty()) {
            row(key = "address") {
                ActionRow(
                    title = pluralStringResource(R.plurals.format_share_address, addresses.size),
                    onClick = { onShare(addresses.joinToString("\n")) },
                    text = stringResource(R.string.format_share_address_desc),
                    icon = R.drawable.ic_share,
                )
            }
        }
    }
}

// The chapters have the times of the whole video. In a clip of it they would be wrong.

@Composable
private fun RowPlace.PartRow(draft: FormatDraft, length: Int, onChange: (Boolean) -> Unit) {
    val clip = draft.clip
    SwitchRow(
        title = stringResource(R.string.format_only_part),
        checked = clip != null,
        onCheckedChange = onChange,
        text =
            when {
                draft.splitsChapters -> stringResource(R.string.format_not_with_chapters)
                clip == null -> null
                else ->
                    stringResource(
                        R.string.format_part_length,
                        lengthText(clip.seconds),
                        lengthText(length),
                    )
            },
        icon = R.drawable.ic_content_cut,
        enabled = !draft.splitsChapters,
    )
}

@Composable
private fun RowPlace.ChapterRow(draft: FormatDraft, count: Int, onChange: (Boolean) -> Unit) {
    val isCut = draft.clip != null
    SwitchRow(
        title = pluralStringResource(R.plurals.format_split, count, count),
        checked = draft.splitsChapters,
        onCheckedChange = onChange,
        text =
            stringResource(
                if (isCut) R.string.format_not_with_part else R.string.format_split_desc,
            ),
        icon = R.drawable.ic_bookmark,
        enabled = !isCut,
    )
}

/** Both ends of a clip, to drag or to tap on. A new place counts once the finger lets go. */
@Composable
private fun RowPlace.ClipRow(
    clip: VideoClip,
    length: Int,
    onChange: (VideoClip) -> Unit,
    onEnterTimes: (FormatDialog) -> Unit,
) {
    val slider =
        rememberRangeSliderState(
            startValue = clip.start.toFloat(),
            endValue = clip.end.toFloat(),
            trackRange = 0f..length.toFloat(),
        )
    LaunchedEffect(clip) { slider.move(clip.start.toFloat(), clip.end.toFloat()) }
    val shown = clipBetween(slider.startValue, slider.endValue, length)
    PlainRow(padding = PaddingValues(CardGap)) {
        Column {
            RangeSlider(
                state = slider,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp, end = 12.dp),
                // This slider does not notice that a tap has been cancelled.
                onValueChange = { if (!Taps.isCancelled) slider.move(it.start, it.endInclusive) },
                onValueChangeFinished = {
                    onChange(clipBetween(slider.startValue, slider.endValue, length))
                },
                track = { SliderDefaults.Track(it, drawStopIndicator = null) },
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(CardGap),
                verticalArrangement = Arrangement.spacedBy(CardGap),
            ) {
                TimeButton(
                    label = stringResource(R.string.clip_start),
                    seconds = shown.start,
                    onClick = { onEnterTimes(FormatDialog.Start) },
                    modifier = Modifier.weight(1f),
                )
                TimeButton(
                    label = stringResource(R.string.clip_end),
                    seconds = shown.end,
                    onClick = { onEnterTimes(FormatDialog.End) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Neither end can pass the other one, so they have to make room for each other. */
private fun RangeSliderState.move(start: Float, end: Float) {
    startValue = trackRange.start
    endValue = end
    startValue = start
}

@Composable
private fun TimeButton(
    label: String,
    seconds: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.Button },
        shape = SelkieShapes.Field,
        color = MaterialTheme.colorScheme.inset,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(lengthText(seconds), style = MaterialTheme.typography.titleMedium.counting())
        }
    }
}
