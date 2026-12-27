package app.brokoli5191.selkie.ui.command

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.ui.component.ConfirmDialog
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.ScreenFrame
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.component.textInClipboard
import app.brokoli5191.selkie.ui.navigation.Navigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/** @param id 0 for a new template */
@Composable
fun TemplatePage(
    id: Int,
    navigator: Navigator,
    viewModel: TemplateViewModel = koinViewModel { parametersOf(id) },
) {
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val isDone by viewModel.isDone.collectAsStateWithLifecycle()
    // Going back works only while the page is in front, and somebody may have left the app.
    LifecycleResumeEffect(isDone) {
        if (isDone) navigator.back()
        onPauseOrDispose {}
    }
    val template = saved
    if (template == null) {
        ScreenFrame(stringResource(R.string.template), onBack = navigator::back) {}
    } else {
        Editor(template, viewModel, navigator)
    }
}

private enum class Question {
    Leave,
    Delete,
}

@Composable
private fun Editor(saved: CommandTemplate, viewModel: TemplateViewModel, navigator: Navigator) {
    val draft = rememberTemplateDraft(saved)
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    var question by rememberSaveable { mutableStateOf<Question?>(null) }

    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val actions =
        remember(draft, viewModel, navigator, apps, context, scope) {
            EditorActions(
                draft = draft,
                viewModel = viewModel,
                navigator = navigator,
                apps = apps,
                context = context,
                scope = scope,
                onQuestion = { question = it },
            )
        }

    BackHandler(enabled = draft.isChanged, onBack = actions::back)
    TemplateScreen(draft, shortcuts, actions, snackbars)
    when (question) {
        Question.Leave ->
            ConfirmDialog(
                title = stringResource(R.string.command_unsaved),
                text = stringResource(R.string.command_unsaved_desc),
                action = stringResource(R.string.discard),
                onConfirm = navigator::back,
                onDismiss = { question = null },
                isDestructive = true,
            )
        Question.Delete ->
            DeleteTemplatesDialog(
                count = 1,
                onConfirm = viewModel::delete,
                onDismiss = { question = null },
            )
        null -> {}
    }
}

private class EditorActions(
    private val draft: TemplateDraft,
    private val viewModel: TemplateViewModel,
    private val navigator: Navigator,
    private val apps: OtherApps,
    private val context: Context,
    private val scope: CoroutineScope,
    private val onQuestion: (Question) -> Unit,
) : TemplateActions {
    override fun back() {
        if (draft.isChanged) onQuestion(Question.Leave) else navigator.back()
    }

    override fun save() = viewModel.save(draft.name.text.toString(), draft.command.text.toString())

    override fun delete() = onQuestion(Question.Delete)

    override fun paste() {
        scope.launch {
            val text = withContext(Dispatchers.IO) { context.textInClipboard() }
            if (text.isBlank()) apps.say(R.string.command_nothing_to_paste)
            else draft.command.insert(text)
        }
    }

    override fun openDocumentation() = apps.openPage(DOCUMENTATION)
}
