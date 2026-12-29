package app.brokoli5191.selkie.ui.format

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.VideoInfo
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ChangingText
import app.brokoli5191.selkie.ui.component.CheckRow
import app.brokoli5191.selkie.ui.component.ChoiceRow
import app.brokoli5191.selkie.ui.component.Heading
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.Unfolding
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.text.audioFormatText
import app.brokoli5191.selkie.ui.text.videoFormatText

/** Formats with the same parts, together with what their rows say. */
@Immutable
internal class FormatGroup(
    val parts: FormatParts,
    val options: List<FormatOption>,
    val labels: Map<String, FormatLabel>,
) {
    constructor(
        group: Map.Entry<FormatParts, List<FormatOption>>,
        labels: FormatLabels,
    ) : this(group.key, group.value, labels.of(group.value))
}

@get:StringRes
private val FormatParts.title: Int
    get() =
        when (this) {
            FormatParts.VideoWithSound -> R.string.format_video_with_sound
            FormatParts.VideoOnly -> R.string.format_video_without_sound
            FormatParts.SoundOnly -> R.string.format_sound
        }

/** Leads to the file itself, or is null if yt-dlp puts the file together from many small ones. */
internal val FormatOption.address: String?
    get() = format.url?.ifEmpty { null }

internal fun FormatLabels.ofSuggestion(
    suggestion: Combination,
    info: VideoInfo,
    kind: DownloadKind,
    settings: Settings,
    hasSubtitles: Boolean,
): FormatLabel =
    if (kind == DownloadKind.Audio && suggestion.formats.any { it.stream.hasVideo }) {
        ofSoundIn(suggestion.formats.first(), suggestion.conversionFor(kind, settings))
    } else {
        ofWhole(
            combination = suggestion,
            container = info.containerOf(suggestion, kind, settings, hasSubtitles),
            conversion = suggestion.conversionFor(kind, settings),
        )
    }

/**
 * What yt-dlp takes if nobody picks anything.
 *
 * @param label null if that is not known yet. Then the row says what the settings ask for.
 * @param canBeLeft whether there is anything else to choose
 * @param shortage says that there is not enough room for it
 */
internal fun LazyListScope.suggestion(
    label: FormatLabel?,
    kind: DownloadKind,
    settings: Settings,
    isChosen: Boolean,
    canBeLeft: Boolean,
    shortage: String?,
    onChoose: () -> Unit,
) {
    groupHeading(R.string.suggested)
    group {
        row(key = "suggestion") {
            val quality =
                label?.quality
                    ?: if (kind == DownloadKind.Audio) audioFormatText(settings)
                    else videoFormatText(settings)
            val details = label?.details ?: stringResource(R.string.format_picked_later)
            if (canBeLeft) {
                ChoiceRow(
                    title = quality,
                    selected = isChosen,
                    onClick = onChoose,
                    text = details.ifEmpty { null },
                    warning = shortage,
                )
            } else if (details.isEmpty()) {
                PlainRow { Text(quality) }
            } else {
                TextRow(quality, details)
            }
        }
    }
}

/**
 * One of the groups that a format can be in.
 *
 * @param hint what a choice in this group means
 * @param isPicked whether somebody has picked [chosen] by hand. Otherwise only the suggestion above
 *   is ticked.
 * @param shortage says that there is not enough room for what is chosen
 * @param isOpen whether all of them are in view and not only the best ones
 * @param onLeaveOut chooses none of them, or is null if that is not possible
 */
internal fun LazyListScope.formatGroup(
    group: FormatGroup,
    @StringRes hint: Int?,
    chosen: Combination?,
    isPicked: Boolean,
    shortage: String?,
    isOpen: Boolean,
    onOpen: () -> Unit,
    onChoose: (FormatOption) -> Unit,
    onLeaveOut: (() -> Unit)?,
    onShareAddress: (String) -> Unit,
) {
    val options = group.options
    val inView = if (isOpen) options else options.best(chosen)
    groupHeading(group.parts.title, hint)
    group {
        rows(inView, key = { "format ${it.id}" }) { option ->
            FormatRow(
                option = option,
                label = group.labels.getValue(option.id),
                isChosen = isPicked && chosen != null && option in chosen,
                // It is about all of them, but the sound of a video is not what makes it large.
                shortage = shortage.takeIf { isPicked && option == chosen?.formats?.firstOrNull() },
                canBeOneOfMany =
                    option.parts == FormatParts.SoundOnly && chosen?.takesSeveralSounds == true,
                onChoose = { onChoose(option) },
                onShareAddress = onShareAddress,
            )
        }
        if (inView.size < options.size) {
            row(key = "all ${group.parts}") {
                ActionRow(
                    title = stringResource(R.string.format_show_all, options.size),
                    onClick = onOpen,
                    icon = R.drawable.ic_keyboard_arrow_down,
                )
            }
        }
        if (onLeaveOut != null) {
            row(key = "no video") {
                ChoiceRow(
                    title = stringResource(R.string.format_no_video),
                    selected = isPicked && chosen?.isOnlySound == true,
                    onClick = onLeaveOut,
                )
            }
        }
    }
}

/** @param canBeOneOfMany whether a tap leaves the others of its group as they are */
@Composable
private fun RowPlace.FormatRow(
    option: FormatOption,
    label: FormatLabel,
    isChosen: Boolean,
    shortage: String?,
    canBeOneOfMany: Boolean,
    onChoose: () -> Unit,
    onShareAddress: (String) -> Unit,
) {
    val share = option.address?.let { { onShareAddress(it) } }
    val shareLabel = pluralStringResource(R.plurals.format_share_address, 1)
    val details = label.details.ifEmpty { null }
    if (canBeOneOfMany) {
        CheckRow(
            title = label.quality,
            checked = isChosen,
            onCheckedChange = { onChoose() },
            text = details,
            onLongClick = share,
            longClickLabel = shareLabel,
        )
    } else {
        ChoiceRow(
            title = label.quality,
            selected = isChosen,
            onClick = onChoose,
            text = details,
            warning = shortage,
            onLongClick = share,
            longClickLabel = shareLabel,
        )
    }
}

/**
 * The name of a group. It moves together with its rows.
 *
 * @param hint a sentence that can change with every choice
 */
internal fun LazyListScope.groupHeading(@StringRes name: Int, @StringRes hint: Int? = null) {
    item(key = name, contentType = "heading") {
        Column(animatedItem()) {
            Heading(stringResource(name))
            Unfolding(hint) {
                ChangingText(
                    text = stringResource(it),
                    modifier =
                        Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp).semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
