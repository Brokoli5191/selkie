package app.brokoli5191.selkie.ui.sheet

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.links.findLinks
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.Heading
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.RowGroup
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.foldUp
import app.brokoli5191.selkie.ui.component.unfold
import kotlinx.coroutines.flow.drop

/**
 * Asks for links. As long as nothing is written, the button takes them from the clipboard: that is
 * where most of them come from.
 *
 * @param links those that were there before, to edit them
 */
@Composable
internal fun LinksStep(
    links: List<String>,
    savedLinks: List<String>,
    actions: SheetActions,
    modifier: Modifier = Modifier,
) {
    val field = rememberTextFieldState(links.joinToString("\n"))
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    // Turning the phone changes nothing about the text.
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { problem = null }
    }
    fun goOnWith(found: List<String>, @StringRes otherwise: Int) {
        if (found.isEmpty()) {
            problem = otherwise
        } else {
            field.setTextAndPlaceCursorAtEnd(found.joinToString("\n"))
            actions.take(found)
        }
    }

    val isEmpty = field.text.isBlank()
    SheetPage(
        button = {
            MainButton(
                text = stringResource(if (isEmpty) R.string.paste else R.string.proceed),
                onClick = {
                    if (isEmpty) goOnWith(actions.paste(), R.string.no_link_in_clipboard)
                    else goOnWith(findLinks(field.text.toString()), R.string.no_link_in_text)
                },
                icon = if (isEmpty) R.drawable.ic_content_paste else null,
                isWide = true,
            )
        },
        modifier = modifier,
    ) {
        SheetTitle(
            stringResource(if (links.isEmpty()) R.string.add_link else R.string.edit_links),
        )
        TextInput(
            state = field,
            label = stringResource(R.string.link),
            hint = stringResource(R.string.links_hint),
            problem = problem?.let { stringResource(it) },
            trailing =
                if (isEmpty) {
                    null
                } else {
                    {
                        IconAction(
                            icon = R.drawable.ic_close,
                            label = stringResource(R.string.clear),
                            onClick = { field.setTextAndPlaceCursorAtEnd("") },
                        )
                    }
                },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
        )
        AnimatedVisibility(savedLinks.isNotEmpty(), enter = unfold(), exit = foldUp()) {
            Column {
                Heading(stringResource(R.string.saved_urls), Modifier.padding(top = 16.dp))
                RowGroup {
                    rows(savedLinks.take(LINKS_IN_VIEW), key = { it }) { link ->
                        LinkRow(link, onClick = { actions.take(listOf(link)) }) {
                            actions.forget(link)
                        }
                    }
                    // Whoever moves to a new phone can bring hundreds.
                    val hidden = savedLinks.size - LINKS_IN_VIEW
                    if (hidden > 0) {
                        row("all") {
                            val count = savedLinks.size
                            ActionRow(
                                title =
                                    pluralStringResource(R.plurals.download_links, count, count),
                                onClick = { actions.take(savedLinks) },
                                text = pluralStringResource(R.plurals.more_links, hidden, hidden),
                                icon = R.drawable.ic_download,
                            )
                        }
                    }
                }
            }
        }
    }
}
