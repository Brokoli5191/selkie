package app.brokoli5191.selkie.ui.format

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.DialogCheck
import app.brokoli5191.selkie.ui.component.FilterToggle
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.theme.inset

/**
 * Which subtitles come along. Nothing if the video has none.
 *
 * @param inView those that need no dialog
 */
internal fun LazyListScope.subtitleRows(
    subtitles: OfferedSubtitles,
    inView: List<SubtitleLanguage>,
    draft: FormatDraft,
    onChange: (FormatDraft) -> Unit,
    onShowAll: () -> Unit,
) {
    val others = subtitles.all - inView.toSet()
    if (subtitles.all.isEmpty()) return
    groupHeading(R.string.format_subtitles)
    group {
        if (inView.isNotEmpty()) {
            row(key = "languages") {
                PlainRow {
                    LanguageChips(subtitles, inView, draft.languages) { onChange(draft.toggle(it)) }
                }
            }
        }
        if (others.isNotEmpty()) {
            row(key = "all languages") {
                ActionRow(
                    title =
                        stringResource(
                            if (others.all { it.isAutomatic }) R.string.auto_subtitle
                            else R.string.format_more_languages,
                        ),
                    onClick = onShowAll,
                    icon = R.drawable.ic_translate,
                )
            }
        }
        if (subtitles.newIn(draft.languages).isNotEmpty()) {
            row(key = "remember languages") {
                SwitchRow(
                    title = stringResource(R.string.format_remember_languages),
                    checked = draft.remembersLanguages,
                    onCheckedChange = { onChange(draft.copy(remembersLanguages = it)) },
                    icon = R.drawable.ic_bookmark,
                )
            }
        }
    }
}

@Composable
private fun LanguageChips(
    subtitles: OfferedSubtitles,
    languages: List<SubtitleLanguage>,
    chosen: List<String>,
    onToggle: (SubtitleLanguage) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        languages.forEach { language ->
            FilterToggle(
                text = subtitles.nameOf(language),
                selected = language.code in chosen,
                onClick = { onToggle(language) },
                container = MaterialTheme.colorScheme.inset,
            )
        }
    }
}

/** All subtitles of the video, with a way to search if there are many of them. */
@Composable
internal fun LanguageDialog(
    subtitles: OfferedSubtitles,
    chosen: List<String>,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var codes by rememberSaveable { mutableStateOf(chosen) }
    val query = rememberTextFieldState()
    val keyboard = LocalSoftwareKeyboardController.current
    val found = subtitles.search(query.text.toString())
    CardDialog(
        title = stringResource(R.string.subtitle_language),
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = stringResource(R.string.done),
                onClick = {
                    onDismiss()
                    onConfirm(codes)
                },
            ),
    ) {
        Column {
            if (subtitles.all.size > OfferedSubtitles.IN_VIEW) {
                TextInput(
                    state = query,
                    modifier = Modifier.padding(bottom = 8.dp),
                    placeholder = stringResource(R.string.format_search_language),
                    icon = R.drawable.ic_search,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onKeyboardAction = { keyboard?.hide() },
                )
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(found, key = SubtitleLanguage::code) { language ->
                    DialogCheck(
                        text = subtitles.nameOf(language),
                        checked = language.code in codes,
                        onCheckedChange = {
                            codes = if (it) codes + language.code else codes - language.code
                        },
                    )
                }
                if (found.isEmpty()) {
                    item { Text(stringResource(R.string.format_no_language_found)) }
                }
            }
        }
    }
}
