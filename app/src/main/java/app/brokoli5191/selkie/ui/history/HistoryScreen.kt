package app.brokoli5191.selkie.ui.history

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.component.BackAction
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.EndSelectionAction
import app.brokoli5191.selkie.ui.component.FilterChips
import app.brokoli5191.selkie.ui.component.FilterToggle
import app.brokoli5191.selkie.ui.component.Heading
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SelectionToolbar
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.contentMargin
import app.brokoli5191.selkie.ui.home.dayText
import app.brokoli5191.selkie.ui.scene.Picture
import app.brokoli5191.selkie.ui.text.label
import app.brokoli5191.selkie.ui.theme.RowGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.screen

interface HistoryActions {
    fun back()

    fun openSearch()

    fun closeSearch()

    fun toggle(type: MediaType)

    fun toggle(website: String)

    /** Opens the file if there is one, otherwise the same as [showDetails]. */
    fun open(entry: HistoryEntry)

    fun showDetails(entry: HistoryEntry)

    /** Chooses an entry, or lets go of it if it is chosen already. */
    fun toggle(entry: HistoryEntry)

    /** Chooses everything that is in the list right now. */
    fun chooseAll()

    fun chooseNone()

    fun shareChosen()

    fun downloadChosen()

    fun copyChosenLinks()

    /** Asks before it does something. */
    fun removeChosen()
}

/**
 * Everything that was ever downloaded.
 *
 * @param state null as long as nobody knows what there is
 * @param search what somebody looks for, null while nobody does
 */
@Composable
fun HistoryScreen(
    state: HistoryState?,
    search: TextFieldState?,
    actions: HistoryActions,
    snackbars: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val chosen = state?.chosen.orEmpty()
    val isChoosing = chosen.isNotEmpty()
    BackHandler(enabled = isChoosing || search != null) {
        if (isChoosing) actions.chooseNone() else actions.closeSearch()
    }
    val listState = rememberLazyListState()
    StartAgainAtTop(listState, state?.list?.filter?.words.orEmpty(), isSearching = search != null)
    Screen(
        title =
            if (isChoosing) stringResource(R.string.selected_item_count, chosen.size)
            else stringResource(R.string.all_downloads),
        modifier = modifier,
        onBack = actions::back,
        actions = { if (state != null) ListActions(state, actions) },
        mainAction = {
            SelectionToolbar(chosen.size) { if (state != null) ChosenActions(state, actions) }
        },
        snackbars = snackbars,
        listState = listState,
        navigation = {
            if (isChoosing) EndSelectionAction(actions::chooseNone) else BackAction(actions::back)
        },
        mainActionPosition = FabPosition.Center,
        bar =
            if (search == null || isChoosing) null
            else {
                { SearchBar(search, listState, onBack = actions::closeSearch) }
            },
    ) {
        if (state != null) history(state, actions)
    }
}

/** What can be done with the whole list. */
@Composable
private fun ListActions(state: HistoryState, actions: HistoryActions) {
    if (state.chosen.isNotEmpty()) {
        IconAction(
            icon = R.drawable.ic_select_all,
            label = stringResource(R.string.select_all),
            onClick = actions::chooseAll,
            enabled = state.chosen.size < state.list.entries.size,
        )
    } else if (!state.list.isHistoryEmpty) {
        IconAction(R.drawable.ic_search, stringResource(R.string.search), actions::openSearch)
    }
}

@Composable
private fun ChosenActions(state: HistoryState, actions: HistoryActions) {
    val chosen = state.chosen
    // Nothing is chosen any more while the toolbar leaves, but it does not turn gray for that.
    val hasFiles = chosen.isEmpty() || chosen.any { it !in state.withoutFiles }
    val hasLinks = chosen.isEmpty() || chosen.any { !state.list.entries[it]?.link.isNullOrEmpty() }
    IconAction(
        icon = R.drawable.ic_share,
        label = stringResource(R.string.share),
        onClick = actions::shareChosen,
        enabled = hasFiles,
    )
    IconAction(
        icon = R.drawable.ic_download,
        label = stringResource(R.string.download_again),
        onClick = actions::downloadChosen,
        enabled = hasLinks,
    )
    IconAction(
        icon = R.drawable.ic_link,
        label = stringResource(R.string.history_copy_links),
        onClick = actions::copyChosenLinks,
        enabled = hasLinks,
    )
    IconAction(
        icon = R.drawable.ic_delete,
        label = stringResource(R.string.remove),
        onClick = actions::removeChosen,
    )
}

private fun LazyListScope.history(state: HistoryState, actions: HistoryActions) {
    val list = state.list
    if (list.isHistoryEmpty) {
        item(key = "empty") {
            EmptyState(Picture.History, stringResource(R.string.history_empty), animatedItem())
        }
        return
    }
    if (list.types.isNotEmpty() || list.websites.isNotEmpty()) {
        item(key = "filters") { Filters(list, actions, animatedItem().padding(bottom = 20.dp)) }
    }
    if (list.rows.isEmpty()) {
        item(key = "nothing") {
            EmptyState(
                R.drawable.ic_search,
                stringResource(list.filter.whyNothingFits),
                animatedItem(),
            )
        }
    }
    items(
        count = list.rows.size,
        key = { list.rows[it].key },
        contentType = { list.rows[it]::class },
    ) { index ->
        when (val row = list.rows[index]) {
            is HistoryRow.Day -> Heading(dayText(row.day), animatedItem())
            is HistoryRow.Download -> Download(row, state, actions)
        }
    }
}

/** The words are not to blame if a filter hides what they would find. */
@get:StringRes
private val HistoryFilter.whyNothingFits: Int
    get() =
        when {
            words.isBlank() -> R.string.nothing_matches
            type == null && website == null -> R.string.nothing_found
            else -> R.string.history_nothing_found_filtered
        }

@Composable
private fun Filters(list: HistoryList, actions: HistoryActions, modifier: Modifier) {
    FilterChips(modifier) {
        list.types.forEach {
            FilterToggle(stringResource(it.label), it == list.filter.type, { actions.toggle(it) })
        }
        list.websites.forEach {
            FilterToggle(it, it == list.filter.website, { actions.toggle(it) })
        }
    }
}

@Composable
private fun LazyItemScope.Download(
    row: HistoryRow.Download,
    state: HistoryState,
    actions: HistoryActions,
) {
    val id = row.entry.id
    HistoryItem(
        entry = row.entry,
        corners = SelkieShapes.restingRow(row.index, row.count),
        isFileGone = id in state.withoutFiles,
        isChosen = if (state.chosen.isEmpty()) null else id in state.chosen,
        showsUploader = state.list.filter.words.isNotBlank(),
        actions = actions,
        modifier =
            animatedItem().padding(bottom = if (row.index == row.count - 1) 20.dp else RowGap),
    )
}

/** A place to write instead of the title. The list below it follows every letter. */
@Composable
private fun SearchBar(words: TextFieldState, listState: LazyListState, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val margin = contentMargin()
    // The surface keeps taps away from the rows that lie behind it.
    Surface(color = MaterialTheme.colorScheme.screen) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                        ),
                    )
                    .padding(top = 4.dp, bottom = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.padding(start = 4.dp)) { BackAction(onBack) }
            TextInput(
                state = words,
                modifier =
                    Modifier.padding(start = margin.coerceAtLeast(56.dp), end = margin)
                        .focusRequester(focus),
                placeholder = stringResource(R.string.search),
                trailing =
                    if (words.text.isEmpty()) null
                    else {
                        {
                            IconAction(
                                icon = R.drawable.ic_close,
                                label = stringResource(R.string.history_clear_search),
                                onClick = { words.clearText() },
                            )
                        }
                    },
                container = MaterialTheme.colorScheme.card,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { keyboard?.hide() },
            )
        }
    }
    LaunchedEffect(focus) {
        // It also comes back after a selection, and then somebody wants to see the list.
        if (words.text.isEmpty()) focus.requestFocus()
    }
    LaunchedEffect(listState, keyboard) {
        snapshotFlow { listState.isScrollInProgress }.collect { if (it) keyboard?.hide() }
    }
}

/**
 * Shows the first of the things that were found, wherever the list was before. Otherwise it would
 * hold on to the row that happened to be at the top.
 */
@Composable
private fun StartAgainAtTop(listState: LazyListState, words: String, isSearching: Boolean) {
    val before = remember { SearchBefore(words, isSearching) }
    SideEffect {
        val isTitleInView = isSearching != before.isSearching && !listState.canScrollBackward
        if (words != before.words || isTitleInView) listState.requestScrollToItem(0)
        before.words = words
        before.isSearching = isSearching
    }
}

private class SearchBefore(var words: String, var isSearching: Boolean)
