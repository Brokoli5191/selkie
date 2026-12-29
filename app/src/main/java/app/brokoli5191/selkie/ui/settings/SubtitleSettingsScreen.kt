package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.SubtitleConversion
import app.brokoli5191.selkie.settings.Extras
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ConfirmDialog
import app.brokoli5191.selkie.ui.component.ConnectedChoiceRow
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.PickerRow
import app.brokoli5191.selkie.ui.component.RowGroupScope
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.util.ProjectLinks

private enum class SubtitleDialog {
    Languages,
    Pattern,
    Translated,
}

/** Which subtitles come with a download, and how. */
@Composable
fun SubtitleSettingsScreen(
    settings: Settings,
    onOpenPage: (url: String) -> Unit,
    onBack: () -> Unit,
    snackbars: SnackbarHostState = remember { SnackbarHostState() },
) {
    var dialog by rememberSaveable { mutableStateOf<SubtitleDialog?>(null) }
    val isOn = settings[Subtitles.IsOn]
    Screen(stringResource(R.string.settings_subtitles), onBack = onBack, snackbars = snackbars) {
        group {
            row(key = "download subtitles") {
                SwitchRow(
                    title = stringResource(R.string.download_subtitles),
                    icon = R.drawable.ic_subtitles,
                    checked = isOn,
                    onCheckedChange = { settings[Subtitles.IsOn] = it },
                )
            }
        }
        if (isOn && settings[Extras.SponsorBlock]) {
            item(key = "sponsorblock") {
                Notice(
                    text = stringResource(R.string.subtitles_sponsorblock),
                    icon = R.drawable.ic_info,
                    modifier = animatedItem().padding(bottom = 20.dp),
                )
            }
        }
        group { choiceRows(settings, isOn, onOpen = { dialog = it }) }
        group { fileRows(settings, isOn) }
        heading(R.string.settings_for_experts)
        group {
            row(key = "subtitles pattern") {
                ActionRow(
                    title = stringResource(R.string.subtitles_pattern),
                    icon = R.drawable.ic_edit,
                    onClick = { dialog = SubtitleDialog.Pattern },
                    text = settings[Subtitles.Languages].ifEmpty { stringResource(R.string.none) },
                    enabled = isOn,
                )
            }
        }
    }
    when (dialog) {
        SubtitleDialog.Languages ->
            SubtitleLanguagesDialog(
                patterns = settings[Subtitles.Languages],
                onSave = { settings[Subtitles.Languages] = it },
                onDismiss = { dialog = null },
            )
        SubtitleDialog.Pattern ->
            PatternDialog(
                settings = settings,
                onOpenDocs = { onOpenPage("${ProjectLinks.YT_DLP}#subtitle-options") },
                onDismiss = { dialog = null },
            )
        SubtitleDialog.Translated ->
            ConfirmDialog(
                title = stringResource(R.string.subtitles_translated_question),
                text = stringResource(R.string.subtitles_translated_warning),
                action = stringResource(R.string.subtitles_turn_on),
                onConfirm = { settings[Subtitles.Translated] = true },
                onDismiss = { dialog = null },
            )
        null -> Unit
    }
}

/** Which ones to take. */
private fun RowGroupScope.choiceRows(
    settings: Settings,
    isOn: Boolean,
    onOpen: (SubtitleDialog) -> Unit,
) {
    row(key = "subtitles languages") {
        ActionRow(
            title = stringResource(R.string.subtitles_languages),
            icon = R.drawable.ic_translate,
            onClick = { onOpen(SubtitleDialog.Languages) },
            text = subtitleLanguagesText(settings[Subtitles.Languages]),
            enabled = isOn,
        )
    }
    row(key = Subtitles.Automatic.key) {
        SwitchRow(
            title = stringResource(R.string.subtitles_automatic),
            icon = R.drawable.ic_auto_awesome,
            checked = settings[Subtitles.Automatic],
            onCheckedChange = { settings[Subtitles.Automatic] = it },
            text = stringResource(R.string.subtitles_automatic_desc),
            enabled = isOn,
        )
    }
    row(key = Subtitles.Translated.key) {
        val hasAutomatic = settings[Subtitles.Automatic]
        SwitchRow(
            title = stringResource(R.string.subtitles_translated),
            icon = R.drawable.ic_public,
            checked = settings[Subtitles.Translated],
            onCheckedChange = {
                if (it) onOpen(SubtitleDialog.Translated)
                else settings[Subtitles.Translated] = false
            },
            text =
                stringResource(
                    if (hasAutomatic) R.string.subtitles_translated_desc
                    else R.string.subtitles_translated_off,
                ),
            enabled = isOn && hasAutomatic,
        )
    }
}

/** What becomes of them. */
private fun RowGroupScope.fileRows(settings: Settings, isOn: Boolean) {
    row(key = "subtitles save") {
        val place = settings.subtitlePlace
        ConnectedChoiceRow(
            title = stringResource(R.string.subtitles_save),
            icon = R.drawable.ic_folder,
            options = SubtitlePlace.entries,
            selected = place,
            onSelect = { settings.subtitlePlace = it },
            label = { stringResource(it.label) },
            text = place.explanation?.let { stringResource(it) },
            enabled = isOn,
        )
    }
    row(key = Subtitles.Conversion.key) {
        PickerRow(
            title = stringResource(R.string.convert_subtitle),
            icon = R.drawable.ic_swap_horiz,
            options =
                listOf(
                    SubtitleConversion.None,
                    SubtitleConversion.Srt,
                    SubtitleConversion.Vtt,
                    SubtitleConversion.Ass,
                    SubtitleConversion.Lrc,
                ),
            selected = settings[Subtitles.Conversion],
            onSelect = { settings[Subtitles.Conversion] = it },
            label = { it.format?.uppercase() ?: stringResource(R.string.as_on_website) },
            enabled = isOn,
            explanation = { conversion -> conversion.explanation?.let { stringResource(it) } },
        )
    }
}

@Composable
private fun PatternDialog(settings: Settings, onOpenDocs: () -> Unit, onDismiss: () -> Unit) {
    val field = rememberTextFieldState(settings[Subtitles.Languages])
    val patterns = field.text.toString()
    ExpertDialog(
        title = stringResource(R.string.subtitles_pattern),
        field = field,
        hint = stringResource(R.string.subtitles_pattern_hint),
        problem =
            unreadablePattern(patterns)?.let {
                stringResource(R.string.settings_not_understood, it)
            },
        onSave = { settings[Subtitles.Languages] = tidyPatterns(patterns) },
        onOpenDocs = onOpenDocs,
        onDismiss = onDismiss,
    )
}

/** Where the subtitles of a video are. Songs always have files next to them. */
internal enum class SubtitlePlace(
    @get:StringRes val label: Int,
    @get:StringRes val explanation: Int? = null,
) {
    Files(R.string.subtitles_as_files),
    Video(R.string.subtitles_in_video, R.string.subtitles_in_video_desc),
    Both(R.string.subtitles_both, R.string.subtitles_both_desc),
}

internal var Settings.subtitlePlace: SubtitlePlace
    get() =
        when {
            !this[Subtitles.Embed] -> SubtitlePlace.Files
            this[Subtitles.KeepFiles] -> SubtitlePlace.Both
            else -> SubtitlePlace.Video
        }
    set(place) {
        this[Subtitles.Embed] = place != SubtitlePlace.Files
        this[Subtitles.KeepFiles] = place == SubtitlePlace.Both
    }

@get:StringRes
private val SubtitleConversion.explanation: Int?
    get() =
        when (this) {
            SubtitleConversion.None -> null
            SubtitleConversion.Srt -> R.string.subtitles_srt_desc
            SubtitleConversion.Vtt -> R.string.subtitles_vtt_desc
            SubtitleConversion.Ass -> R.string.subtitles_ass_desc
            SubtitleConversion.Lrc -> R.string.subtitles_lrc_desc
        }
