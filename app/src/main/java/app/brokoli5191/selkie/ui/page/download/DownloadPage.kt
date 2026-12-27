package app.brokoli5191.selkie.ui.page.download

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.ui.common.HapticFeedback.slightHapticFeedback
import app.brokoli5191.selkie.ui.common.LocalWindowWidthState
import app.brokoli5191.selkie.ui.component.SelectionGroupItem
import app.brokoli5191.selkie.ui.component.SelectionGroupRow
import app.brokoli5191.selkie.ui.component.SelkieModalBottomSheet
import app.brokoli5191.selkie.ui.page.download.configure.Config
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialog
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.Action
import app.brokoli5191.selkie.ui.page.download.configure.DownloadDialogViewModel.SelectionState
import app.brokoli5191.selkie.ui.page.download.configure.FormatPage
import app.brokoli5191.selkie.ui.page.download.configure.PlaylistSelectionPage
import app.brokoli5191.selkie.util.FileUtil
import app.brokoli5191.selkie.util.getErrorReport
import app.brokoli5191.selkie.util.makeToast
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

enum class Filter(val label: Int) {
    All(R.string.all),
    Active(R.string.status_downloading),
    Stopped(R.string.status_canceled),
    Finished(R.string.status_completed);

    fun matches(state: TaskState): Boolean =
        when (this) {
            All -> true
            Active -> state.isActive
            Stopped -> state.isStopped
            Finished -> state is TaskState.Completed
        }
}

@Composable
fun DownloadPage(
    onMenuOpen: () -> Unit,
    dialogViewModel: DownloadDialogViewModel,
    downloader: Downloader = koinInject(),
) {
    val view = LocalView.current
    val tasks by downloader.tasks.collectAsStateWithLifecycle()
    val progress by downloader.progress.collectAsStateWithLifecycle()

    DownloadList(
        tasks = tasks,
        progress = progress,
        onMenuOpen = onMenuOpen,
        onAdd = {
            view.slightHapticFeedback()
            dialogViewModel.postAction(Action.ShowSheet())
        },
        onAction = rememberTaskActions(downloader),
    )
    DownloadSheets(dialogViewModel)
}

@Composable
private fun rememberTaskActions(downloader: Downloader): (Task, TaskAction) -> Unit {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    return { task, action ->
        when (action) {
            TaskAction.Cancel -> downloader.cancel(task.id)
            TaskAction.Restart -> downloader.restart(task.id)
            TaskAction.UseMobileData -> downloader.allowMobileData(task.id)
            TaskAction.Remove -> downloader.remove(task.id)
            is TaskAction.OpenFile ->
                FileUtil.openFile(action.file) { context.makeToast(R.string.file_unavailable) }

            is TaskAction.ShareFile -> context.share(action.file)
            is TaskAction.OpenLink -> uriHandler.openUri(action.link)
            TaskAction.CopyLink -> {
                clipboard.setText(AnnotatedString(task.url))
                context.makeToast(R.string.link_copied)
            }

            is TaskAction.CopyError -> {
                clipboard.setText(AnnotatedString(getErrorReport(action.error, task.url)))
                context.makeToast(R.string.error_copied)
            }
        }
    }
}

private fun Context.share(file: String) {
    val intent = FileUtil.createIntentForSharingFile(file)
    if (intent == null) makeToast(R.string.file_unavailable)
    else startActivity(Intent.createChooser(intent, getString(R.string.share)))
}

/** The sheet for a new download and the pages that follow it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheets(viewModel: DownloadDialogViewModel, onClosed: () -> Unit = {}) {
    val settings: DownloadSettings = koinInject()
    var preferences by remember { mutableStateOf(settings.preferences()) }
    val sheetValue by viewModel.sheetValueFlow.collectAsStateWithLifecycle()
    val state by viewModel.sheetStateFlow.collectAsStateWithLifecycle()
    val selection by viewModel.selectionStateFlow.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSheet by remember { mutableStateOf(false) }

    LaunchedEffect(sheetValue) {
        if (sheetValue == DownloadDialogViewModel.SheetValue.Expanded) {
            preferences = settings.preferences()
            showSheet = true
        } else if (showSheet) {
            sheetState.hide()
            showSheet = false
            if (selection == SelectionState.Idle) onClosed()
        }
    }

    if (showSheet) {
        DownloadDialog(
            state = state,
            sheetState = sheetState,
            config = Config(),
            preferences = preferences,
            onPreferencesUpdate = { preferences = it },
            onActionPost = viewModel::postAction,
        )
    }

    val onDismissSelection = {
        viewModel.postAction(Action.Reset)
        onClosed()
    }
    when (val current = selection) {
        SelectionState.Idle -> {}
        is SelectionState.FormatSelection ->
            FormatPage(state = current, onDismissRequest = onDismissSelection)

        is SelectionState.PlaylistSelection ->
            PlaylistSelectionPage(state = current, onDismissRequest = onDismissSelection)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadList(
    tasks: List<Task>,
    progress: Map<String, Progress>,
    onMenuOpen: () -> Unit,
    onAdd: () -> Unit,
    onAction: (Task, TaskAction) -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val isCompact = LocalWindowWidthState.current != WindowWidthSizeClass.Expanded
    val sheetState = rememberModalBottomSheetState()
    var filter by rememberSaveable { mutableStateOf(Filter.All) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = remember(tasks, filter) { tasks.filter { filter.matches(it.state) }.asReversed() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.download_queue)) },
                navigationIcon = {
                    if (isCompact) {
                        IconButton(onClick = onMenuOpen) {
                            Icon(
                                imageVector = Icons.Outlined.Menu,
                                contentDescription =
                                    stringResource(R.string.show_navigation_drawer),
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(
                    imageVector = Icons.Outlined.FileDownload,
                    contentDescription = stringResource(R.string.download),
                )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SelectionGroupRow(
                modifier =
                    Modifier.horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                for (entry in Filter.entries) {
                    SelectionGroupItem(selected = filter == entry, onClick = { filter = entry }) {
                        Text(stringResource(entry.label))
                    }
                }
            }
            if (shown.isEmpty()) {
                EmptyQueue()
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 96.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(shown, key = Task::id) { task ->
                        TaskItem(
                            task = task,
                            progress = progress[task.id],
                            modifier =
                                Modifier.animateItem().clickable {
                                    view.slightHapticFeedback()
                                    selectedId = task.id
                                },
                        )
                    }
                }
            }
        }
    }

    val selected = tasks.firstOrNull { it.id == selectedId } ?: return
    val onDismiss: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { selectedId = null }
    }
    SelkieModalBottomSheet(
        sheetState = sheetState,
        contentPadding = PaddingValues(),
        onDismissRequest = onDismiss,
    ) {
        TaskActions(task = selected) { action ->
            onAction(selected, action)
            if (action.closesSheet) onDismiss()
        }
    }
}

@Composable
private fun EmptyQueue() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.you_ll_find_your_downloads_here),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.download_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
