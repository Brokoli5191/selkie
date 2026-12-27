package app.brokoli5191.selkie.ui.page.command

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NewLabel
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskLogs
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.ui.common.HapticFeedback.slightHapticFeedback
import app.brokoli5191.selkie.ui.common.intState
import app.brokoli5191.selkie.ui.component.BackButton
import app.brokoli5191.selkie.ui.component.ClearButton
import app.brokoli5191.selkie.ui.component.CustomCommandTaskItem
import app.brokoli5191.selkie.ui.component.DismissButton
import app.brokoli5191.selkie.ui.component.FilledButtonWithIcon
import app.brokoli5191.selkie.ui.component.OutlinedButtonChip
import app.brokoli5191.selkie.ui.component.OutlinedButtonWithIcon
import app.brokoli5191.selkie.ui.component.PasteFromClipBoardButton
import app.brokoli5191.selkie.ui.component.SelkieDialog
import app.brokoli5191.selkie.ui.component.SelkieModalBottomSheet
import app.brokoli5191.selkie.ui.component.TaskStatus
import app.brokoli5191.selkie.ui.page.settings.command.CommandTemplateDialog
import app.brokoli5191.selkie.util.PreferenceUtil
import app.brokoli5191.selkie.util.PreferenceUtil.updateInt
import app.brokoli5191.selkie.util.TEMPLATE_ID
import app.brokoli5191.selkie.util.findURLsFromString
import app.brokoli5191.selkie.util.getErrorReport
import app.brokoli5191.selkie.util.makeToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TaskListPage(
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (taskId: String) -> Unit,
    downloader: Downloader = koinInject(),
    logs: TaskLogs = koinInject(),
) {
    val tasks by downloader.tasks.collectAsStateWithLifecycle()
    val progress by downloader.progress.collectAsStateWithLifecycle()
    val commands = tasks.filter { it.job is Task.Job.Command }.asReversed()
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var showBottomSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.running_tasks),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    )
                },
                navigationIcon = { BackButton { onNavigateBack() } },
                actions = {},
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showBottomSheet = true },
                modifier = Modifier.padding(vertical = 18.dp, horizontal = 6.dp),
            ) {
                Icon(Icons.Outlined.Add, stringResource(id = R.string.new_task))
            }
        },
    ) { paddings ->
        val clipboardManager = LocalClipboardManager.current
        val context = LocalContext.current
        LazyColumn(
            modifier = Modifier.padding(paddings),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(commands, key = Task::id) { task ->
                val log = remember(task.id) { logs.lines(task.id).flowOn(Dispatchers.IO) }
                val lines by log.collectAsStateWithLifecycle(emptyList())
                val state = task.state
                CustomCommandTaskItem(
                    status = state.toStatus(),
                    progress = progress[task.id]?.fraction,
                    progressText =
                        if (state is TaskState.Failed) state.error.message
                        else lines.lastOrNull().orEmpty(),
                    url = task.url,
                    templateName = task.title,
                    onCancel = { downloader.cancel(task.id) },
                    onCopyError = {
                        if (state is TaskState.Failed) {
                            val report = getErrorReport(state.error, task.url)
                            clipboardManager.setText(AnnotatedString(report))
                            context.makeToast(R.string.error_copied)
                        }
                    },
                    onRestart = { downloader.restart(task.id) },
                    onCopyLog = {
                        clipboardManager.setText(AnnotatedString(lines.joinToString("\n")))
                        context.makeToast(R.string.info_copied)
                    },
                    onShowLog = { onNavigateToDetail(task.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
    val onDismissRequest: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { showBottomSheet = false }
    }

    if (showBottomSheet)
        SelkieModalBottomSheet(
            sheetState = sheetState,
            onDismissRequest = onDismissRequest,
            content = {
                val clipboardManager = LocalClipboardManager.current

                var showTemplateSelectionDialog by remember { mutableStateOf(false) }
                var showTemplateCreatorDialog by remember { mutableStateOf(false) }
                var showTemplateEditorDialog by remember { mutableStateOf(false) }

                val template by
                    remember(
                        showTemplateCreatorDialog,
                        showTemplateSelectionDialog,
                        showTemplateEditorDialog,
                    ) {
                        mutableStateOf(PreferenceUtil.getTemplate())
                    }

                var url by remember { mutableStateOf("") }

                LaunchedEffect(Unit) {
                    val clipboard = clipboardManager.getText()?.text.orEmpty()
                    url = findURLsFromString(clipboard).joinToString("\n")
                }

                Column(Modifier.fillMaxWidth()) {
                    TaskCreatorDialogContent(
                        url = url,
                        onValueChange = { url = it },
                        template = template,
                        onTemplateSelectionClicked = { showTemplateSelectionDialog = true },
                        onNewTemplateClicked = { showTemplateCreatorDialog = true },
                        onEditClicked = { showTemplateEditorDialog = true },
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        item {
                            OutlinedButtonWithIcon(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                onClick = onDismissRequest,
                                icon = Icons.Outlined.Cancel,
                                text = stringResource(R.string.cancel),
                            )
                        }
                        item {
                            FilledButtonWithIcon(
                                onClick = {
                                    view.slightHapticFeedback()
                                    downloader.enqueue(
                                        Task(url = url, job = Task.Job.Command(template)),
                                    )
                                    onDismissRequest()
                                },
                                icon = Icons.Outlined.DownloadDone,
                                text = stringResource(R.string.start),
                            )
                        }
                    }
                }
                if (showTemplateSelectionDialog) {
                    TemplatePickerDialog() { showTemplateSelectionDialog = false }
                }
                if (showTemplateCreatorDialog) {
                    CommandTemplateDialog(
                        onDismissRequest = { showTemplateCreatorDialog = false },
                        confirmationCallback = { scope.launch { TEMPLATE_ID.updateInt(it) } },
                    )
                }
                if (showTemplateEditorDialog) {
                    CommandTemplateDialog(
                        commandTemplate = template,
                        onDismissRequest = { showTemplateEditorDialog = false },
                    )
                }
            },
        )
}

private fun TaskState.toStatus(): TaskStatus =
    when (this) {
        is TaskState.Canceled -> TaskStatus.CANCELED
        is TaskState.Completed -> TaskStatus.FINISHED
        is TaskState.Failed -> TaskStatus.ERROR
        else -> TaskStatus.RUNNING
    }

@Composable
fun ColumnScope.TaskCreatorDialogContent(
    url: String,
    onValueChange: (String) -> Unit = {},
    template: CommandTemplate,
    onTemplateSelectionClicked: () -> Unit = {},
    onNewTemplateClicked: () -> Unit = {},
    onEditClicked: () -> Unit = {},
) {
    Icon(
        modifier = Modifier.align(Alignment.CenterHorizontally),
        imageVector = Icons.Outlined.Add,
        contentDescription = null,
    )
    Text(
        text = stringResource(id = R.string.new_task),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
    Text(
        text = stringResource(R.string.custom_command_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 24.dp),
    )

    OutlinedTextField(
        value = url,
        onValueChange = onValueChange,
        label = { Text(text = stringResource(id = R.string.video_url)) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
        maxLines = 3,
        trailingIcon = {
            if (url.isNotEmpty()) {
                ClearButton { onValueChange("") }
            } else {
                PasteFromClipBoardButton(onPaste = onValueChange)
            }
        },
        textStyle = LocalTextStyle.current.merge(fontFamily = FontFamily.Monospace),
    )

    LazyRow(
        modifier = Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            OutlinedButtonChip(
                icon = Icons.Outlined.Code,
                label = template.name,
                onClick = onTemplateSelectionClicked,
            )
        }
        item {
            OutlinedButtonChip(
                icon = Icons.Outlined.Edit,
                label = stringResource(id = R.string.edit_template, template.name),
                onClick = onEditClicked,
            )
        }
        item {
            OutlinedButtonChip(
                icon = Icons.Outlined.NewLabel,
                label = stringResource(id = R.string.new_template),
                onClick = onNewTemplateClicked,
            )
        }
    }
}

@Composable
fun TemplatePickerDialog(onDismissRequest: () -> Unit = {}) {
    val templateList by PreferenceUtil.templateListStateFlow.collectAsStateWithLifecycle()
    var selectedId by TEMPLATE_ID.intState
    val scrollState =
        rememberLazyListState(
            initialFirstVisibleItemIndex =
                templateList
                    .indexOfFirst { it.id == selectedId }
                    .run { if (this == -1) 0 else this },
        )

    SelkieDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { DismissButton(onClick = onDismissRequest) },
        title = { Text(text = stringResource(id = R.string.template_selection)) },
        icon = { Icon(imageVector = Icons.Outlined.Code, contentDescription = null) },
        text = {
            Box(modifier = Modifier.heightIn(max = 450.dp)) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                LazyColumn(state = scrollState) {
                    item { Spacer(modifier = Modifier.height(4.dp)) }
                    items(templateList) {
                        TemplateSingleChoiceItem(
                            text = it.name,
                            supportingText = it.template,
                            selected = it.id == selectedId,
                        ) {
                            selectedId = it.id
                            TEMPLATE_ID.updateInt(it.id)
                            onDismissRequest()
                        }
                    }
                    item { Spacer(modifier = Modifier.height(4.dp)) }
                }
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        },
    )
}

@Composable
fun TemplateSingleChoiceItem(
    modifier: Modifier = Modifier,
    text: String,
    supportingText: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            modifier
                .selectable(selected = selected, enabled = true, onClick = onClick)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        RadioButton(
            modifier = Modifier.padding(end = 8.dp).clearAndSetSemantics {},
            selected = selected,
            onClick = onClick,
        )
        Column {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = supportingText.replace("\n", " "),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
