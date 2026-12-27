package app.brokoli5191.selkie.ui.command

import android.content.ClipboardManager
import android.content.Context
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.ConfirmDialog
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.util.ProjectLinks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun CommandsPage(
    navigator: Navigator,
    viewModel: CommandsViewModel = koinViewModel(),
    settings: Settings = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var chosen by rememberSaveable { mutableStateOf(emptySet<Int>()) }
    var isDeleting by rememberSaveable { mutableStateOf(false) }
    // Only what is in view can be selected.
    val templates = if (settings[Behavior.Commands]) state?.templates.orEmpty() else emptyList()
    val selected = chosen intersect templates.mapTo(mutableSetOf(), CommandTemplate::id)
    val isSelecting by rememberUpdatedState(selected.isNotEmpty())

    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val actions =
        remember(viewModel, navigator, apps, context, resources, scope) {
            PageActions(
                viewModel = viewModel,
                navigator = navigator,
                apps = apps,
                context = context,
                resources = resources,
                scope = scope,
                snackbars = snackbars,
                isSelecting = { isSelecting },
                onSelect = { chosen = it },
                onDelete = { isDeleting = true },
            )
        }

    BackHandler(enabled = selected.isNotEmpty(), onBack = actions::back)
    CommandsScreen(
        settings = settings,
        state = state,
        selected = selected,
        actions = actions,
        snackbars = snackbars,
    )
    if (isDeleting && selected.isNotEmpty()) {
        DeleteTemplatesDialog(
            count = selected.size,
            onConfirm = {
                viewModel.delete(selected)
                chosen = emptySet()
            },
            onDismiss = { isDeleting = false },
        )
    }
}

/** Asks before templates are gone for good. */
@Composable
internal fun DeleteTemplatesDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = pluralStringResource(R.plurals.command_delete, count, count),
        text = stringResource(R.string.command_delete_desc),
        action = stringResource(R.string.delete),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        isDestructive = true,
    )
}

/** What yt-dlp's options are and what they do, written by the people who make it. */
internal const val DOCUMENTATION = "${ProjectLinks.YT_DLP}#usage-and-options"

private class PageActions(
    private val viewModel: CommandsViewModel,
    private val navigator: Navigator,
    private val apps: OtherApps,
    private val context: Context,
    private val resources: Resources,
    private val scope: CoroutineScope,
    private val snackbars: SnackbarHostState,
    private val isSelecting: () -> Boolean,
    private val onSelect: (Set<Int>) -> Unit,
    private val onDelete: () -> Unit,
) : CommandsActions {
    override fun back() {
        if (isSelecting()) onSelect(emptySet()) else navigator.back()
    }

    override fun openDocumentation() = apps.openPage(DOCUMENTATION)

    override fun writeTemplate() = navigator.open(Route.Template(0))

    override fun edit(template: CommandTemplate) = navigator.open(Route.Template(template.id))

    override fun add(template: CommandTemplate) = viewModel.add(template)

    override fun select(ids: Set<Int>) = onSelect(ids)

    override fun delete(ids: Set<Int>) = onDelete()

    override fun export(ids: Set<Int>) {
        // There can be a password in a command.
        apps.copy(viewModel.export(ids), R.string.command_exported, isSecret = true)
        onSelect(emptySet())
    }

    override fun exportAll() =
        apps.copy(viewModel.export(), R.string.command_exported, isSecret = true)

    override fun import() {
        scope.launch {
            val text = withContext(Dispatchers.IO) { context.textInClipboard() }
            snackbars.showSnackbar(resources.describe(viewModel.import(text)))
        }
    }

    override fun add(shortcut: OptionShortcut) = viewModel.add(shortcut)

    override fun remove(shortcut: OptionShortcut) {
        viewModel.remove(shortcut)
        scope.launch {
            snackbars.currentSnackbarData?.dismiss()
            val result =
                snackbars.showSnackbar(
                    message = resources.getString(R.string.command_shortcut_removed),
                    actionLabel = resources.getString(R.string.command_undo),
                    duration = SnackbarDuration.Long,
                )
            if (result == SnackbarResult.ActionPerformed) viewModel.add(shortcut)
        }
    }
}

/** Android tells the user about this, so it is only for when somebody has asked for it. */
internal fun Context.textInClipboard(): String {
    val clip = getSystemService<ClipboardManager>()?.primaryClip ?: return ""
    return (0 until clip.itemCount).joinToString("\n") { clip.getItemAt(it).coerceToText(this) }
}

/** @param imported null if there was nothing to import */
internal fun Resources.describe(imported: Imported?): String {
    if (imported == null) return getString(R.string.command_no_export)
    val templates =
        getQuantityString(
            R.plurals.command_template_count,
            imported.templates,
            imported.templates,
        )
    val shortcuts =
        getQuantityString(
            R.plurals.command_shortcut_count,
            imported.shortcuts,
            imported.shortcuts,
        )
    return when {
        imported.templates > 0 && imported.shortcuts > 0 ->
            getString(R.string.command_imported_both, templates, shortcuts)
        imported.templates > 0 -> getString(R.string.command_imported, templates)
        imported.shortcuts > 0 -> getString(R.string.command_imported, shortcuts)
        else -> getString(R.string.command_nothing_new)
    }
}
