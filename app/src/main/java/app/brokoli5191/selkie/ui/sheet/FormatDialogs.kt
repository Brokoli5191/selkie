package app.brokoli5191.selkie.ui.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.AudioChoice
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.ConnectedChoice
import app.brokoli5191.selkie.ui.component.DialogChoice
import app.brokoli5191.selkie.ui.component.OptionChips
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.text.label

/** Asks how videos shall look. This is the setting for all of them. */
@Composable
internal fun VideoFormatDialog(settings: Settings, onDismiss: () -> Unit) {
    var format by rememberSaveable { mutableStateOf(settings[Formats.Video]) }
    var resolution by rememberSaveable { mutableStateOf(settings[Formats.MaxResolution]) }
    FormatDialog(
        title = stringResource(R.string.video_format_for_all),
        settings = settings,
        onSave = {
            settings[Formats.Video] = format
            settings[Formats.MaxResolution] = resolution
        },
        onDismiss = onDismiss,
    ) {
        ConnectedChoice(
            options = listOf(VideoFormat.Quality, VideoFormat.Compatible),
            selected = format,
            onSelect = { format = it },
            label = { stringResource(it.title) },
        )
        Text(stringResource(format.explanation), Modifier.padding(top = 12.dp))
        DialogHeading(stringResource(R.string.maximum_resolution))
        OptionChips(
            options = Resolution.entries,
            selected = resolution,
            onSelect = { resolution = it },
            label = { it.label },
        )
    }
}

/** Asks how songs shall sound. This is the setting for all of them. */
@Composable
internal fun AudioFormatDialog(settings: Settings, onDismiss: () -> Unit) {
    var format by rememberSaveable { mutableStateOf(settings[Formats.Audio]) }
    var quality by rememberSaveable { mutableStateOf(settings[Formats.Quality]) }
    FormatDialog(
        title = stringResource(R.string.audio_format_for_all),
        settings = settings,
        onSave = {
            settings[Formats.Audio] = format
            settings[Formats.Quality] = quality
        },
        onDismiss = onDismiss,
    ) {
        Column(Modifier.selectableGroup()) {
            AudioChoice.entries.forEach {
                DialogChoice(
                    text = it.title,
                    selected = it == format,
                    onClick = { format = it },
                    explanation = stringResource(it.explanation),
                )
            }
        }
        DialogHeading(stringResource(R.string.audio_quality))
        OptionChips(
            options = AudioQuality.entries,
            selected = quality,
            onSelect = { quality = it },
            label = { it.label },
        )
    }
}

@Composable
private fun FormatDialog(
    title: String,
    settings: Settings,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    CardDialog(
        title = title,
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = stringResource(R.string.save),
                onClick = {
                    onSave()
                    // Otherwise the choice would not count.
                    settings[Formats.HasOwnSorting] = false
                    onDismiss()
                },
            ),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (settings[Formats.HasOwnSorting]) {
                Text(
                    text = stringResource(R.string.turns_off_own_sorting),
                    modifier = Modifier.padding(bottom = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}

@Composable
private fun DialogHeading(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )
}

val VideoFormat.title: Int
    get() =
        when (this) {
            VideoFormat.Quality -> R.string.best_quality
            VideoFormat.Compatible -> R.string.plays_everywhere
        }

val VideoFormat.explanation: Int
    get() =
        when (this) {
            VideoFormat.Quality -> R.string.best_quality_desc
            VideoFormat.Compatible -> R.string.plays_everywhere_desc
        }

val AudioChoice.title: String
    @Composable
    get() =
        when (this) {
            AudioChoice.Original -> stringResource(R.string.as_on_website)
            AudioChoice.M4a -> "M4A"
            AudioChoice.Opus -> "Opus"
            AudioChoice.ToMp3 -> stringResource(R.string.convert_to, "MP3")
            AudioChoice.ToM4a -> stringResource(R.string.convert_to, "M4A")
        }

val AudioChoice.explanation: Int
    get() =
        when (this) {
            AudioChoice.Original -> R.string.audio_original_desc
            AudioChoice.M4a -> R.string.audio_m4a_desc
            AudioChoice.Opus -> R.string.audio_opus_desc
            AudioChoice.ToMp3 -> R.string.audio_to_mp3_desc
            AudioChoice.ToM4a -> R.string.audio_to_m4a_desc
        }
