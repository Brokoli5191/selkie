package app.brokoli5191.selkie.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ConfirmDialog
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.theme.RowGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card

/**
 * What yt-dlp will not download again.
 *
 * @param state null as long as the file is read
 * @param onImport adds what is in the clipboard
 * @param onRemoveFound removes everything that fits the search
 */
@Composable
fun ArchiveScreen(
    state: ArchiveState?,
    onSearch: (String) -> Unit,
    onImport: () -> Unit,
    onRemove: (ArchiveItem) -> Unit,
    onRemoveFound: () -> Unit,
    onBack: () -> Unit,
    snackbars: SnackbarHostState,
) {
    val found = state?.items.orEmpty()
    var asksToRemove by rememberSaveable { mutableStateOf(false) }
    val field = rememberTextFieldState(state?.query.orEmpty())
    val search by rememberUpdatedState(onSearch)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { search(it) } }

    Screen(
        title = stringResource(R.string.archive_title),
        onBack = onBack,
        subtitle =
            if (state == null || state.count == 0) null
            else pluralStringResource(R.plurals.archive_count, state.count, state.count),
        actions = {
            IconAction(
                icon = R.drawable.ic_content_paste,
                label = stringResource(R.string.import_from_clipboard),
                onClick = onImport,
            )
            if (found.isNotEmpty()) {
                IconAction(
                    icon = R.drawable.ic_delete,
                    label =
                        stringResource(
                            if (state?.query.isNullOrBlank()) R.string.archive_remove_all
                            else R.string.archive_remove_found,
                        ),
                    onClick = { asksToRemove = true },
                )
            }
        },
        snackbars = snackbars,
    ) {
        if (state == null) return@Screen
        if (state.count == 0) {
            item(key = "empty") {
                EmptyState(
                    R.drawable.ic_checklist,
                    stringResource(R.string.archive_empty),
                    animatedItem(),
                )
            }
            return@Screen
        }
        item(key = "search") { SearchField(field, Modifier.padding(bottom = 20.dp)) }
        if (found.isEmpty()) {
            item(key = "nothing") {
                EmptyState(
                    R.drawable.ic_search,
                    stringResource(R.string.nothing_found),
                    animatedItem(),
                )
            }
        }
        // Not a group, because it would create an object for each of the thousands of rows.
        items(count = found.size, key = { found[it].entry.line }) { index ->
            Entry(found[index], index, count = found.size, onRemove = onRemove)
        }
    }
    if (asksToRemove) {
        ConfirmDialog(
            title = pluralStringResource(R.plurals.archive_remove_question, found.size, found.size),
            text = stringResource(R.string.archive_remove_explained),
            action = stringResource(R.string.remove),
            onConfirm = onRemoveFound,
            onDismiss = { asksToRemove = false },
            isDestructive = true,
        )
    }
}

@Composable
private fun SearchField(field: TextFieldState, modifier: Modifier) {
    TextInput(
        state = field,
        modifier = modifier,
        placeholder = stringResource(R.string.search),
        icon = R.drawable.ic_search,
        trailing =
            if (field.text.isEmpty()) null
            else {
                {
                    IconAction(
                        icon = R.drawable.ic_close,
                        label = stringResource(R.string.clear),
                        onClick = field::clearText,
                    )
                }
            },
        container = MaterialTheme.colorScheme.card,
    )
}

@Composable
private fun LazyItemScope.Entry(
    item: ArchiveItem,
    index: Int,
    count: Int,
    onRemove: (ArchiveItem) -> Unit,
) {
    val place = RowPlace(SelkieShapes.row(index, count), MaterialTheme.colorScheme.card)
    val entry = item.entry
    place.PlainRow(animatedItem().padding(bottom = if (index == count - 1) 20.dp else RowGap)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.title ?: entry.mediaId)
                Text(
                    text = if (item.title == null) entry.website else entry.line,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            IconAction(
                icon = R.drawable.ic_close,
                label = stringResource(R.string.remove_named, item.title ?: entry.mediaId),
                onClick = { onRemove(item) },
                modifier = Modifier.offset(x = 12.dp),
            )
        }
    }
}
