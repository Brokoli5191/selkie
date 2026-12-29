package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.OutputTemplate
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ConnectedChoiceRow
import app.brokoli5191.selkie.ui.component.RowGroupScope
import app.brokoli5191.selkie.ui.component.SwitchRow

private enum class NameStyle(@StringRes val label: Int, val template: String?) {
    Title(R.string.title, OutputTemplate.TITLE),
    TitleAndId(R.string.file_names_title_and_id, OutputTemplate.TITLE_AND_ID),
    Own(R.string.file_names_own, null);

    companion object {
        fun of(template: String): NameStyle = entries.find { it.template == template } ?: Own
    }
}

/** What files are called. */
internal fun RowGroupScope.fileNameRows(settings: Settings, onEditTemplate: () -> Unit) {
    val template = settings[Storage.NameTemplate]
    val style = NameStyle.of(template)
    row(key = Storage.NameTemplate.key) {
        ConnectedChoiceRow(
            title = stringResource(R.string.file_names),
            icon = R.drawable.ic_label,
            options = NameStyle.entries,
            selected = style,
            onSelect = {
                val chosen = it.template ?: settings[Storage.OwnNameTemplate]
                // Until somebody writes one, their own is the same as one of the others.
                if (it != NameStyle.of(chosen)) onEditTemplate()
                else settings[Storage.NameTemplate] = chosen
            },
            label = { stringResource(it.label) },
            text = exampleName(template, sampleVideo(), settings[Storage.PlainNames]),
        )
    }
    if (style == NameStyle.Own) {
        row(key = Storage.OwnNameTemplate.key) {
            ActionRow(
                title = stringResource(R.string.file_names_template),
                icon = R.drawable.ic_edit,
                onClick = onEditTemplate,
                text = template,
            )
        }
    }
    row(key = Storage.PlainNames.key) {
        SwitchRow(
            title = stringResource(R.string.file_names_plain),
            icon = R.drawable.ic_cleaning_services,
            checked = settings[Storage.PlainNames],
            onCheckedChange = { settings[Storage.PlainNames] = it },
        )
    }
}

private const val ID_WITH_LIMIT = "%(id).${OutputTemplate.MAX_ID_BYTES}B"

/** Asks for a template and shows what it does. */
@Composable
internal fun NameTemplateDialog(
    settings: Settings,
    onOpenDocs: () -> Unit,
    onDismiss: () -> Unit,
) {
    val current = settings[Storage.NameTemplate]
    val isOwn = NameStyle.of(current) == NameStyle.Own
    val field = rememberTextFieldState(if (isOwn) current else settings[Storage.OwnNameTemplate])
    val template = field.text.toString().trim()
    val example = exampleName(template, sampleVideo(), settings[Storage.PlainNames])
    ExpertDialog(
        title = stringResource(R.string.file_names_template),
        field = field,
        hint = example?.let { stringResource(R.string.file_names_example, it) },
        problem = templateProblem(template)?.text(),
        onSave = {
            settings[Storage.OwnNameTemplate] = template
            settings[Storage.NameTemplate] = template
        },
        onOpenDocs = onOpenDocs,
        onDismiss = onDismiss,
    )
}

@Composable
private fun TemplateProblem.text(): String =
    when (this) {
        is TemplateProblem.Unreadable -> stringResource(R.string.settings_not_understood, part)
        TemplateProblem.NoTitle ->
            stringResource(R.string.file_names_no_title, OutputTemplate.BASENAME)
        TemplateProblem.NoLimit ->
            stringResource(R.string.file_names_no_limit, OutputTemplate.BASENAME)
        TemplateProblem.NoIdLimit -> stringResource(R.string.file_names_no_id_limit, ID_WITH_LIMIT)
        TemplateProblem.NoExtension ->
            stringResource(R.string.file_names_no_extension, OutputTemplate.EXTENSION)
        TemplateProblem.LeavesFolder -> stringResource(R.string.file_names_outside)
    }

/** The fields that people use most, by the names that yt-dlp has for them. */
@Composable
private fun sampleVideo(): Map<String, String> {
    val title = stringResource(R.string.file_names_example_title)
    val uploader = stringResource(R.string.file_names_example_uploader)
    val playlist = stringResource(R.string.folder_example_playlist)
    return mapOf(
        "title" to title,
        "fulltitle" to title,
        "id" to "a1B2c3D4e5F",
        "ext" to "mp4",
        "uploader" to uploader,
        "channel" to uploader,
        "playlist" to playlist,
        "playlist_title" to playlist,
        "playlist_index" to "3",
        "extractor" to "youtube",
        "extractor_key" to SAMPLE_WEBSITE,
        "upload_date" to "20260419",
        "duration" to "205",
        "duration_string" to "3-25",
        "width" to "1920",
        "height" to "1080",
        "resolution" to "1920x1080",
        "fps" to "30",
    )
}

/** This is how yt-dlp writes it. */
internal const val SAMPLE_WEBSITE = "Youtube"
