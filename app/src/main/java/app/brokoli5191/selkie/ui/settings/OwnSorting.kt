package app.brokoli5191.selkie.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.AudioFormat
import app.brokoli5191.selkie.download.AudioQuality
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.formatSorter
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.QuietButton

/** Whether the user's own order of formats counts. An empty one does nothing. */
internal val Settings.hasOwnSorting: Boolean
    get() = this[Formats.HasOwnSorting] && this[Formats.Sorting].isNotEmpty()

/**
 * An own order that chooses what Selkie chooses without one.
 *
 * It is not the same text. Selkie begins with `lang` and tells yt-dlp in a second argument to look
 * for a picture without sound. That one is left out as soon as there is an own order, and then
 * `lang` in front would take a small file with picture and sound together, because the large
 * pictures have no language. So `lang` comes after the resolution here, and `+hasaud` before it
 * prefers pictures without sound among equal ones.
 */
internal fun DownloadPreferences.sortingToStartFrom(decodesAv1: Boolean): String {
    val plain = copy(customSorting = "")
    if (!preferOriginalAudio) return plain.copy(type = MediaType.Video).formatSorter(decodesAv1)
    val silent = plain.copy(preferOriginalAudio = false)
    val picture =
        silent
            .copy(
                type = MediaType.Video,
                audioFormat = AudioFormat.Any,
                audioQuality = AudioQuality.Highest,
            )
            .formatSorter(decodesAv1)
            .fields()
    val hasResolution = picture.any { it.removePrefix("+").substringBefore(':') == "res" }
    val sound = silent.copy(type = MediaType.Audio).formatSorter(decodesAv1).fields()
    return (picture +
            listOfNotNull("res".takeUnless { hasResolution }) +
            listOf("+hasaud", "lang") +
            sound)
        .joinToString(",")
}

/** The first part of an order that yt-dlp cannot read. It would refuse every download then. */
internal fun unreadableField(sorting: String): String? =
    sorting.fields().find { !SortingField.matches(it) }

private fun String.fields(): List<String> = split(',').map(String::trim).filter(String::isNotEmpty)

private val SortingField = Regex("""\+?[a-zA-Z0-9_]+([~:].*)?""")

/**
 * Asks for an own order of formats.
 *
 * @param startText makes one that does the same as the settings
 */
@Composable
internal fun SortingDialog(
    sorting: String,
    startText: () -> String,
    onSave: (String) -> Unit,
    onOpenDocs: () -> Unit,
    onDismiss: () -> Unit,
) {
    val field = rememberTextFieldState(sorting.ifEmpty(startText))
    val fields = field.text.toString().fields()
    val unreadable = unreadableField(field.text.toString())
    ExpertDialog(
        title = stringResource(R.string.own_sorting),
        field = field,
        hint = stringResource(R.string.format_sorting_hint),
        problem = unreadable?.let { stringResource(R.string.settings_not_understood, it) },
        onSave = { onSave(fields.joinToString(",")) },
        onOpenDocs = onOpenDocs,
        onDismiss = onDismiss,
        canSave = unreadable == null && fields.isNotEmpty(),
    ) {
        QuietButton(
            text = stringResource(R.string.format_start_from_settings),
            onClick = { field.setTextAndPlaceCursorAtEnd(startText()) },
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
