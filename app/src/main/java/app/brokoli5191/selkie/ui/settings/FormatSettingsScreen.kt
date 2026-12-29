package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.AudioConversion
import app.brokoli5191.selkie.download.AudioFormat
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.settings.hasOwnSorting
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ConnectedChoiceRow
import app.brokoli5191.selkie.ui.component.PickerRow
import app.brokoli5191.selkie.ui.component.RowGroupScope
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.sheet.explanation
import app.brokoli5191.selkie.ui.sheet.title
import app.brokoli5191.selkie.ui.text.label
import app.brokoli5191.selkie.util.ProjectLinks

/**
 * What videos look like and songs sound like, and what goes into the files.
 *
 * @param startText makes an own order of formats that does the same as the settings
 */
@Composable
fun FormatSettingsScreen(
    settings: Settings,
    startText: () -> String,
    onOpenPage: (url: String) -> Unit,
    onBack: () -> Unit,
    snackbars: SnackbarHostState = remember { SnackbarHostState() },
) {
    var editsSorting by rememberSaveable { mutableStateOf(false) }
    Screen(stringResource(R.string.format), onBack = onBack, snackbars = snackbars) {
        group {
            row(key = Formats.Start.key) {
                ConnectedChoiceRow(
                    title = stringResource(R.string.format_new_downloads),
                    icon = R.drawable.ic_download,
                    options = StartType.entries,
                    selected = settings[Formats.Start],
                    onSelect = { settings[Formats.Start] = it },
                    label = { stringResource(it.label) },
                )
            }
        }
        heading(R.string.video)
        group { videoRows(settings) }
        heading(R.string.audio)
        group { audioRows(settings) }
        heading(R.string.settings_for_experts)
        group { sortingRows(settings, onEdit = { editsSorting = true }) }
    }
    if (editsSorting) {
        SortingDialog(
            sorting = settings[Formats.Sorting],
            startText = startText,
            onSave = {
                settings[Formats.Sorting] = it
                settings[Formats.HasOwnSorting] = true
            },
            onOpenDocs = { onOpenPage("${ProjectLinks.YT_DLP}#sorting-formats") },
            onDismiss = { editsSorting = false },
        )
    }
}

private fun RowGroupScope.videoRows(settings: Settings) {
    row(key = "format") {
        val format = settings[Formats.Video]
        ConnectedChoiceRow(
            title = stringResource(R.string.format),
            icon = R.drawable.ic_movie,
            options = listOf(VideoFormat.Quality, VideoFormat.Compatible),
            selected = format,
            onSelect = { settings[Formats.Video] = it },
            label = { stringResource(it.title) },
            text = settings.whyNoChoice() ?: stringResource(format.explanation),
            enabled = !settings.hasOwnSorting,
        )
    }
    row(key = Formats.MaxResolution.key) {
        PickerRow(
            title = stringResource(R.string.maximum_resolution),
            icon = R.drawable.ic_high_quality,
            options = Resolution.entries,
            selected = settings[Formats.MaxResolution],
            onSelect = { settings[Formats.MaxResolution] = it },
            label = { it.label },
            enabled = !settings.hasOwnSorting,
            text = settings.whyNoChoice(),
        )
    }
    row(key = "format mkv") {
        val isNeeded = settings[Subtitles.IsOn] && settings[Subtitles.Embed]
        SwitchRow(
            title = stringResource(R.string.format_mkv),
            icon = R.drawable.ic_archive,
            checked = isNeeded || settings[Formats.MergeToMkv],
            onCheckedChange = { settings[Formats.MergeToMkv] = it },
            text =
                stringResource(
                    if (isNeeded) R.string.format_mkv_because_of_subtitles
                    else R.string.format_mkv_desc,
                ),
            enabled = !isNeeded,
        )
    }
    row(key = Extras.Thumbnail.key) {
        SwitchRow(
            title = stringResource(R.string.format_preview_picture),
            icon = R.drawable.ic_image,
            checked = settings[Extras.Thumbnail],
            onCheckedChange = { settings[Extras.Thumbnail] = it },
            text = stringResource(R.string.format_preview_picture_desc),
        )
    }
}

private fun RowGroupScope.audioRows(settings: Settings) {
    row(key = "audio format") { AudioFormatRow(settings) }
    row(key = Formats.Quality.key) {
        val counts =
            !settings.hasOwnSorting || settings[Formats.Audio].conversion != AudioConversion.None
        PickerRow(
            title = stringResource(R.string.audio_quality),
            icon = R.drawable.ic_graphic_eq,
            options = AudioQuality.entries,
            selected = settings[Formats.Quality],
            onSelect = { settings[Formats.Quality] = it },
            label = { it.label },
            enabled = counts,
            text = if (counts) null else settings.whyNoChoice(),
        )
    }
    row(key = Formats.PreferOriginalAudio.key) {
        SwitchRow(
            title = stringResource(R.string.prefer_original_audio),
            icon = R.drawable.ic_mic,
            checked = settings[Formats.PreferOriginalAudio],
            onCheckedChange = { settings[Formats.PreferOriginalAudio] = it },
            text = settings.whyNoChoice() ?: stringResource(R.string.prefer_original_audio_desc),
            enabled = !settings.hasOwnSorting,
        )
    }
    row(key = Extras.Metadata.key) {
        SwitchRow(
            title = stringResource(R.string.format_song_details),
            icon = R.drawable.ic_article,
            checked = settings[Extras.Metadata],
            onCheckedChange = { settings[Extras.Metadata] = it },
            text = stringResource(R.string.format_song_details_desc),
        )
    }
    row(key = Extras.CropArtwork.key) {
        val hasCover = settings[Extras.Metadata]
        SwitchRow(
            title = stringResource(R.string.format_square_covers),
            icon = R.drawable.ic_album,
            checked = settings[Extras.CropArtwork],
            onCheckedChange = { settings[Extras.CropArtwork] = it },
            text = if (hasCover) null else stringResource(R.string.format_square_covers_off),
            enabled = hasCover,
        )
    }
}

/** An own order of formats says which stream to take. What becomes of it is still to choose. */
@Composable
private fun RowPlace.AudioFormatRow(settings: Settings) {
    val choice = settings[Formats.Audio]
    val options =
        if (settings.hasOwnSorting) AudioChoice.entries.filter { it.format == AudioFormat.Any }
        else AudioChoice.entries
    PickerRow(
        title = stringResource(R.string.format),
        icon = R.drawable.ic_music_note,
        options = options,
        selected = if (choice in options) choice else AudioChoice.Original,
        onSelect = { settings[Formats.Audio] = it },
        label = { it.title },
        explanation = { stringResource(it.explanation) },
    )
}

private fun RowGroupScope.sortingRows(settings: Settings, onEdit: () -> Unit) {
    row(key = Formats.HasOwnSorting.key) {
        SwitchRow(
            title = stringResource(R.string.own_sorting),
            icon = R.drawable.ic_sort,
            checked = settings.hasOwnSorting,
            onCheckedChange = {
                if (it && settings[Formats.Sorting].isEmpty()) onEdit()
                else settings[Formats.HasOwnSorting] = it
            },
            text = stringResource(R.string.format_own_sorting_desc),
        )
    }
    if (settings.hasOwnSorting) {
        row(key = Formats.Sorting.key) {
            ActionRow(
                title = stringResource(R.string.format_sorting_order),
                icon = R.drawable.ic_edit,
                onClick = onEdit,
                text = settings[Formats.Sorting],
            )
        }
    }
}

/** Why a choice of formats does not count now. Null if it does. */
@Composable
private fun Settings.whyNoChoice(): String? =
    if (hasOwnSorting) stringResource(R.string.format_own_sorting_decides) else null

@get:StringRes
private val StartType.label: Int
    get() =
        when (this) {
            StartType.LastUsed -> R.string.format_last_used
            StartType.Video -> R.string.video
            StartType.Audio -> R.string.audio
        }
