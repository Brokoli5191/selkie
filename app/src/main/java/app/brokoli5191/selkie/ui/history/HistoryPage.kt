package app.brokoli5191.selkie.ui.history

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.links.withoutLogin
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.details.EntryActions
import app.brokoli5191.selkie.ui.details.EntryDetails
import app.brokoli5191.selkie.ui.details.RemoveDialog
import app.brokoli5191.selkie.ui.details.sayRemoved
import app.brokoli5191.selkie.ui.navigation.Navigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun HistoryPage(navigator: Navigator, viewModel: HistoryViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.checkFiles()
        onStopOrDispose {}
    }

    var isSearching by rememberSaveable { mutableStateOf(false) }
    val words = rememberTextFieldState()
    LaunchedEffect(viewModel, words) {
        snapshotFlow { words.text.toString() }.collect(viewModel::search)
    }

    var openId by rememberSaveable { mutableStateOf<Int?>(null) }
    var idsToRemove by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val actions =
        remember(viewModel, navigator, words, apps, scope, resources) {
            Actions(
                viewModel = viewModel,
                navigator = navigator,
                words = words,
                apps = apps,
                messages = Messages(snackbars, resources, scope),
                scope = scope,
                onSearch = { isSearching = it },
                onDetails = { openId = it.id },
                onRemove = { entries -> idsToRemove = entries.map { it.id } },
            )
        }

    HistoryScreen(
        state = state,
        search = words.takeIf { isSearching },
        actions = actions,
        snackbars = snackbars,
    )
    val entries = state?.list?.entries.orEmpty()
    entries[openId]?.let { entry ->
        Sheet(onClosed = { openId = null }) { sheet ->
            EntryDetails(
                entry = entry,
                isFileGone = entry.id in state?.withoutFiles.orEmpty(),
                actions = actions,
                sheet = sheet,
            )
        }
    }
    val toRemove = idsToRemove.mapNotNull(entries::get)
    if (toRemove.isNotEmpty()) {
        viewModel.filesLeftOf(toRemove).value?.let { files ->
            RemoveEntries(
                entries = toRemove,
                files = files,
                onConfirm = { withFiles -> actions.remove(toRemove, withFiles) },
                onDismiss = { idsToRemove = emptyList() },
            )
        }
    }
}

/** The files of some entries that nobody has deleted. Null until somebody has looked. */
@Composable
private fun HistoryViewModel.filesLeftOf(entries: List<HistoryEntry>): State<List<HistoryFile>?> =
    produceState<List<HistoryFile>?>(null, entries.map(HistoryEntry::id)) {
        val left = filesOf(entries).toSet()
        value = entries.flatMap(HistoryEntry::files).filter { it.path in left }
    }

/**
 * Asks before some entries leave the history.
 *
 * @param files those that are still there
 */
@Composable
internal fun RemoveEntries(
    entries: List<HistoryEntry>,
    files: List<HistoryFile>,
    onConfirm: (withFiles: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    RemoveDialog(
        count = entries.size,
        fileCount = files.size,
        size = files.sumOf(HistoryFile::size).takeIf { it > 0 },
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        canUndo = true,
    )
}

/** Says something at the bottom of the screen for a while. */
private class Messages(
    private val snackbars: SnackbarHostState,
    private val resources: Resources,
    private val scope: CoroutineScope,
) {
    fun say(@StringRes text: Int, vararg values: Any) {
        scope.launch { snackbars.showSnackbar(resources.getString(text, *values)) }
    }

    fun sayRemoved(count: Int, onUndo: () -> Unit) {
        scope.launch { snackbars.sayRemoved(count, resources, onUndo) }
    }
}

private class Actions(
    private val viewModel: HistoryViewModel,
    private val navigator: Navigator,
    private val words: TextFieldState,
    private val apps: OtherApps,
    private val messages: Messages,
    private val scope: CoroutineScope,
    private val onSearch: (Boolean) -> Unit,
    private val onDetails: (HistoryEntry) -> Unit,
    private val onRemove: (List<HistoryEntry>) -> Unit,
) : HistoryActions, EntryActions {
    private val chosen: List<HistoryEntry>
        get() = viewModel.state.value?.chosenEntries.orEmpty()

    override fun back() = navigator.back()

    override fun openSearch() = onSearch(true)

    override fun closeSearch() {
        onSearch(false)
        words.clearText()
    }

    override fun toggle(type: MediaType) = viewModel.toggle(type)

    override fun toggle(website: String) = viewModel.toggle(website)

    override fun open(entry: HistoryEntry) {
        scope.launch {
            val files = viewModel.filesOf(listOf(entry))
            if (files.isNotEmpty()) {
                apps.open(files)
            } else {
                viewModel.checkFiles()
                onDetails(entry)
            }
        }
    }

    override fun showDetails(entry: HistoryEntry) = onDetails(entry)

    override fun toggle(entry: HistoryEntry) = viewModel.toggle(entry)

    override fun chooseAll() = viewModel.chooseAll()

    override fun chooseNone() = viewModel.chooseNone()

    /** The selection stays, because nobody knows whether the other app has got anything. */
    override fun shareChosen() {
        val entries = chosen.ifEmpty {
            return
        }
        scope.launch {
            val files = viewModel.filesOf(entries)
            if (files.size > SHARED_AT_ONCE)
                messages.say(R.string.history_too_many_files, SHARED_AT_ONCE)
            else apps.share(files)
        }
    }

    override fun downloadChosen() {
        val links =
            chosen.links().ifEmpty {
                return
            }
        viewModel.chooseNone()
        navigator.download(links)
    }

    override fun copyChosenLinks() {
        val links =
            chosen.links().ifEmpty {
                return
            }
        val text = links.joinToString("\n") { it.withoutLogin() }
        if (text.length > COPIED_AT_ONCE) {
            messages.say(R.string.history_too_many_links)
        } else {
            viewModel.chooseNone()
            val isOne = links.size == 1
            apps.copy(text, if (isOne) R.string.link_copied else R.string.history_links_copied)
        }
    }

    override fun removeChosen() = onRemove(chosen)

    /** Can be undone as long as the files are still there. */
    fun remove(entries: List<HistoryEntry>, withFiles: Boolean) {
        val removal = viewModel.remove(entries, withFiles)
        scope.launch {
            // On a full phone, they are still there.
            val areGone = removal.await() ?: return@launch
            if (!areGone) apps.sayNotDeleted()
            else if (!withFiles) messages.sayRemoved(entries.size) { viewModel.restore(entries) }
        }
    }

    override fun open(files: List<String>) = apps.open(files)

    override fun share(files: List<String>) = apps.share(files)

    override fun openPage(url: String) = apps.openPage(url)

    override fun copyLink(url: String) = apps.copy(url.withoutLogin(), R.string.link_copied)

    override fun download(url: String) = navigator.download(listOf(url))

    override fun remove(entry: HistoryEntry) = onRemove(listOf(entry))
}

private fun List<HistoryEntry>.links(): List<String> = map {
    it.link
}
    .filter { it.isNotEmpty() }
    .distinct()

// Everything that goes to another app has to fit into one megabyte, otherwise Selkie crashes.
private const val SHARED_AT_ONCE = 100
private const val COPIED_AT_ONCE = 250_000
