package app.brokoli5191.selkie.ui.home

import android.content.Context
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.cookies.loginPageOf
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.history.HistoryFile
import app.brokoli5191.selkie.links.withoutLogin
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.details.DetailsActions
import app.brokoli5191.selkie.ui.details.EntryDetails
import app.brokoli5191.selkie.ui.details.Recorded
import app.brokoli5191.selkie.ui.details.RemoveDialog
import app.brokoli5191.selkie.ui.details.TaskDetails
import app.brokoli5191.selkie.ui.details.sayRemoved
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.settings.canInstallApps
import app.brokoli5191.selkie.ui.settings.rememberOnResume
import app.brokoli5191.selkie.ui.sheet.StorageAccess
import app.brokoli5191.selkie.ui.sheet.rememberLocalNetworkQuestion
import app.brokoli5191.selkie.ui.sheet.rememberStorageAccess
import app.brokoli5191.selkie.ui.update.AppUpdateActions
import app.brokoli5191.selkie.ui.update.AppUpdateViewModel
import app.brokoli5191.selkie.ui.update.OfferActions
import app.brokoli5191.selkie.util.ProjectLinks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun HomePage(
    navigator: Navigator,
    viewModel: HomeViewModel = koinViewModel(),
    appUpdate: AppUpdateViewModel = koinViewModel(),
    settings: Settings = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Not read here, otherwise everything would be drawn again several times a second.
    val progress = viewModel.progress.collectAsStateWithLifecycle()
    val app by appUpdate.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.checkFiles()
        onStopOrDispose {}
    }

    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var keyToRemove by rememberSaveable { mutableStateOf<String?>(null) }
    var isRemovingAll by rememberSaveable { mutableStateOf(false) }
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val storage = rememberStorageAccess(apps)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val canInstall = rememberOnResume(context::canInstallApps)
    // Selkie may be gone from memory while Android asks.
    var blockedTask by rememberSaveable { mutableStateOf<String?>(null) }
    val askForLocalNetwork =
        rememberLocalNetworkQuestion(
            settings = settings,
            openSettings = apps::openAppSettings,
            onAllowed = { blockedTask?.let(viewModel::restart) },
        )
    val actions =
        remember(viewModel, appUpdate, navigator, apps, storage, scope, context) {
            val offer =
                OfferActions(appUpdate, apps, context) { version ->
                    scope.launch { snackbars.saySkipped(version, context, appUpdate::undoSkip) }
                }
            Actions(
                viewModel = viewModel,
                navigator = navigator,
                apps = apps,
                storage = storage,
                scope = scope,
                onDetails = { openKey = it.key },
                onRemove = { keyToRemove = it },
                onRemoveAll = { isRemovingAll = true },
                onBlocked = {
                    blockedTask = it.id
                    askForLocalNetwork()
                },
                onRemoved = { onUndo ->
                    scope.launch { snackbars.sayRemoved(1, context.resources, onUndo) }
                },
                offer = offer,
            )
        }

    HomeScreen(
        state = state,
        progressOf = { progress.value[it] },
        app = app,
        canInstall = canInstall,
        actions = actions,
        snackbars = snackbars,
    )
    state?.items?.get(openKey)?.let { item ->
        Sheet(onClosed = { openKey = null }) { sheet ->
            when (item) {
                is HomeItem.InQueue -> {
                    val stopped = listOf(item.task).filter { it.state.isStopped }
                    val sizeSoFar by viewModel.sizeOf(stopped)
                    TaskDetails(item.task, actions, sheet, sizeSoFar ?: 0)
                }

                is HomeItem.InHistory ->
                    EntryDetails(
                        entry = item.entry,
                        isFileGone = item.key in state?.withoutFiles.orEmpty(),
                        actions = actions,
                        sheet = sheet,
                    )
            }
        }
    }
    // Both dialogs come when they have something to say, so that nothing in them moves later.
    state?.items?.get(keyToRemove)?.let { item ->
        val task = (item as? HomeItem.InQueue)?.task
        val recording = task?.takeIf { it.hasUnsavedRecording }
        val unfinished = listOfNotNull(task).filter { it.state !is TaskState.Completed }
        val sizeSoFar = viewModel.sizeOf(unfinished).value
        val files = viewModel.filesLeftOf(item).value
        if (sizeSoFar != null && files != null) {
            RemoveDialog(
                fileCount = files.size,
                size = item.sizeOf(files),
                onConfirm = { withFiles -> actions.remove(item, withFiles) },
                onDismiss = { keyToRemove = null },
                canUndo = item is HomeItem.InHistory,
                losesRecording = recording != null,
                recorded = recording?.let { Recorded(viewModel.lengthOf(it), sizeSoFar) },
                sizeSoFar = sizeSoFar,
            )
        }
    }
    val leaving = state?.sections.orEmpty().flatMap { it.removable }
    if (isRemovingAll && leaving.isNotEmpty()) {
        val sizeSoFar by viewModel.sizeOf(leaving)
        sizeSoFar?.let {
            RemoveDialog(
                fileCount = 0,
                size = null,
                onConfirm = { viewModel.removeStopped(leaving.mapTo(mutableSetOf(), Task::id)) },
                onDismiss = { isRemovingAll = false },
                count = leaving.size,
                sizeSoFar = it,
                keepsRecordings = state?.sections.orEmpty().any { it.keepsRecordings },
            )
        }
    }
}

/** How much there is already of [tasks], in bytes. Null until somebody has looked. */
@Composable
private fun HomeViewModel.sizeOf(tasks: List<Task>): State<Long?> =
    produceState(if (tasks.isEmpty()) 0L else null, tasks.map(Task::id)) {
        value = sizeSoFar(tasks)
    }

/** The files of [item] that nobody has deleted. Null until somebody has looked. */
@Composable
private fun HomeViewModel.filesLeftOf(item: HomeItem): State<List<String>?> =
    produceState<List<String>?>(null, item.key) { value = filesOf(item) }

/** The card is gone at once, so this is the only way to take it back. */
private suspend fun SnackbarHostState.saySkipped(
    version: String,
    context: Context,
    onUndo: () -> Unit,
) {
    val answer =
        showSnackbar(
            message = context.getString(R.string.app_update_skipped, version),
            actionLabel = context.getString(R.string.undo),
            duration = SnackbarDuration.Long,
        )
    if (answer == SnackbarResult.ActionPerformed) onUndo()
}

/** How large some of its [files] are together, or null if nobody knows. */
private fun HomeItem.sizeOf(files: List<String>): Long? =
    when (this) {
        is HomeItem.InQueue -> task.size.takeIf { files.size == this.files.size }
        is HomeItem.InHistory ->
            entry.files.filter { it.path in files }.sumOf(HistoryFile::size).takeIf { it > 0 }
    }

private class Actions(
    private val viewModel: HomeViewModel,
    private val navigator: Navigator,
    private val apps: OtherApps,
    private val storage: StorageAccess,
    private val scope: CoroutineScope,
    private val onDetails: (HomeItem) -> Unit,
    private val onRemove: (key: String) -> Unit,
    private val onRemoveAll: () -> Unit,
    private val onBlocked: (Task) -> Unit,
    private val onRemoved: (onUndo: () -> Unit) -> Unit,
    offer: AppUpdateActions,
) : HomeActions, DetailsActions, AppUpdateActions by offer {
    override fun addLink() = navigator.download()

    override fun toggle(state: HomeFilter.StateFilter) = viewModel.toggle(state)

    override fun toggle(type: MediaType) = viewModel.toggle(type)

    override fun resumeAll(tasks: List<Task>) = storage.use { viewModel.restartAll(tasks) }

    override fun removeAll() = onRemoveAll()

    override fun freeSpace() = apps.openStorageSettings()

    override fun openHistory() = navigator.open(Route.History)

    override fun openSettings() = navigator.open(Route.Settings)

    override fun openUpdate() = navigator.open(Route.Updates)

    override fun open(item: HomeItem) {
        if (item.files.isEmpty()) return onDetails(item)
        scope.launch {
            val files = viewModel.filesOf(item)
            if (files.isNotEmpty()) {
                apps.open(files)
            } else {
                viewModel.checkFiles()
                onDetails(item)
            }
        }
    }

    override fun showDetails(item: HomeItem) = onDetails(item)

    override fun open(files: List<String>) = apps.open(files)

    override fun share(files: List<String>) = apps.share(files)

    override fun openPage(url: String) = apps.openPage(url)

    override fun copyLink(url: String) = apps.copy(url.withoutLogin(), R.string.link_copied)

    override fun download(url: String) = navigator.download(listOf(url))

    override fun cancel(task: Task) = viewModel.cancel(task)

    override fun restart(task: Task) = storage.use { viewModel.restart(task.id) }

    override fun allow(task: Task, consent: Consent) = viewModel.allow(task, consent)

    override fun tryNow(task: Task) = viewModel.tryNow(task)

    override fun fix(task: Task, remedy: Remedy) {
        when (remedy) {
            Remedy.SignIn -> navigator.open(Route.SignIn(loginPageOf(task.pageUrl), task.id))
            Remedy.UpdateAndRetry,
            Remedy.InstallComponent -> storage.use { viewModel.updateAndRestart(task) }

            Remedy.ChooseFormat,
            Remedy.ChooseVideos -> navigator.chooseAgain(task)
            Remedy.Retry -> restart(task)
            Remedy.AllowLocalNetwork -> onBlocked(task)
            Remedy.ChangeProxy -> navigator.open(Route.Network)
            Remedy.FreeSpace -> freeSpace()
            Remedy.ChooseFolder -> navigator.open(Route.Folders)
            Remedy.DownloadSelkie -> openPage(ProjectLinks.RELEASES)
            Remedy.DownloadAnyway -> storage.use { viewModel.restartInSpiteOfArchive(task) }
        }
    }

    override fun showLog(task: Task) = navigator.open(Route.Log(task.id))

    override fun copyReport(task: Task) {
        scope.launch { apps.copy(viewModel.reportAbout(task), R.string.error_copied) }
    }

    /** What was in the history can come back as long as its files are still there. */
    fun remove(item: HomeItem, withFiles: Boolean) {
        val removal = viewModel.remove(item, withFiles)
        scope.launch {
            // On a full phone, it is still there.
            val isGone = removal.await() ?: return@launch
            if (!isGone) apps.sayNotDeleted()
            else if (item is HomeItem.InHistory && !withFiles)
                onRemoved { viewModel.restore(item.entry) }
        }
    }

    override fun remove(task: Task) = onRemove(task.id)

    override fun remove(entry: HistoryEntry) = onRemove(HomeItem.InHistory(entry).key)
}
