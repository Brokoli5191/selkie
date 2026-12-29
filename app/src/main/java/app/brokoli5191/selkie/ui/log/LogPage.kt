package app.brokoli5191.selkie.ui.log

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.sheet.StorageAccess
import app.brokoli5191.selkie.ui.sheet.rememberStorageAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun LogPage(
    taskId: String,
    navigator: Navigator,
    viewModel: LogViewModel = koinViewModel { parametersOf(taskId) },
) {
    val task by viewModel.task.collectAsStateWithLifecycle()
    val progress = viewModel.progress.collectAsStateWithLifecycle()
    val text by viewModel.text.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val storage = rememberStorageAccess(apps)
    val scope = rememberCoroutineScope()
    val actions =
        remember(viewModel, navigator, apps, storage, scope) {
            PageActions(viewModel, navigator, apps, storage, scope)
        }
    LogScreen(
        task = task,
        progress = { progress.value },
        text = text,
        actions = actions,
        snackbars = snackbars,
    )
}

private class PageActions(
    private val viewModel: LogViewModel,
    private val navigator: Navigator,
    private val apps: OtherApps,
    private val storage: StorageAccess,
    private val scope: CoroutineScope,
) : LogActions {
    override fun back() = navigator.back()

    override fun copy(log: LogText) = with(log, MAX_COPIED) { apps.copy(it, R.string.log_copied) }

    override fun share(log: LogText) = with(log, MAX_SHARED, apps::shareText)

    override fun cancel() = viewModel.cancel()

    override fun restart() = storage.use(viewModel::restart)

    private fun with(log: LogText, max: Int, action: (String) -> Unit) {
        scope.launch { action(withContext(Dispatchers.Default) { log.lines.toText(max) }) }
    }
}

/**
 * How many characters go to another app, with two bytes for each of them. More than about half a
 * megabyte at once does not arrive there, and Android puts a text that is shared in there twice.
 */
private const val MAX_COPIED = 200_000
private const val MAX_SHARED = 100_000
