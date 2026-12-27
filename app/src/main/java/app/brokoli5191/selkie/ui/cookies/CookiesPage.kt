package app.brokoli5191.selkie.ui.cookies

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.cookies.Website
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What has to be answered before something happens. */
private enum class Question {
    Address,
    RemoveAll,
    SaveFile,
}

@Composable
fun CookiesPage(
    navigator: Navigator,
    settings: Settings = koinInject(),
    viewModel: CookiesViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onVisible()
        onStopOrDispose {}
    }

    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    var toRemove by rememberSaveable { mutableStateOf<String?>(null) }
    val actions =
        remember(viewModel, navigator) {
            PageActions(
                viewModel,
                navigator,
                ask = { question = it },
                askToRemove = { toRemove = it },
            )
        }
    val snackbars = remember { SnackbarHostState() }
    CookiesScreen(settings, state, actions, snackbars)

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val apps = rememberOtherApps(snackbars)
    val file =
        rememberLauncherForActivityResult(CreateDocument("text/plain")) { document ->
            if (document != null) {
                scope.launch {
                    val isSaved = viewModel.saveTo(document)
                    apps.say(
                        if (isSaved) R.string.cookies_file_saved
                        else R.string.cookies_file_not_saved,
                    )
                }
            }
        }
    val fileName = stringResource(R.string.cookies_file_name)
    when (question) {
        Question.Address ->
            AddressDialog(
                onOpen = { navigator.open(Route.SignIn(it)) },
                onDismiss = { question = null },
                onPaste = context::clipboardText,
            )
        Question.RemoveAll ->
            RemoveAllDialog(onConfirm = viewModel::removeAll, onDismiss = { question = null })
        Question.SaveFile ->
            SaveFileDialog(
                onConfirm = { if (!file.tryLaunch(fileName)) apps.say(R.string.no_app_for_this) },
                onDismiss = { question = null },
            )
        null -> {}
    }
    val websites = state?.websites.orEmpty()
    websites
        .find { it.name == toRemove }
        ?.let { website ->
            RemoveWebsiteDialog(
                website = website.name,
                isLast = websites.size == 1,
                onConfirm = {
                    scope.launch {
                        val left = viewModel.remove(website)
                        if (left > 0) snackbars.showSnackbar(resources.cookiesLeft(left))
                    }
                },
                onDismiss = { toRemove = null },
            )
        }
}

private class PageActions(
    private val viewModel: CookiesViewModel,
    private val navigator: Navigator,
    private val ask: (Question) -> Unit,
    private val askToRemove: (website: String) -> Unit,
) : CookiesActions {
    override fun back() = navigator.back()

    override fun signIn() = ask(Question.Address)

    override fun open(website: Website) = navigator.open(Route.SignIn(website.address))

    override fun sendUserAgent(isOn: Boolean) = viewModel.sendUserAgent(isOn)

    override fun remove(website: Website) = askToRemove(website.name)

    override fun removeAll() = ask(Question.RemoveAll)

    override fun saveFile() = ask(Question.SaveFile)
}

/** @return whether there is an app that can choose a place for the file */
private fun ManagedActivityResultLauncher<String, Uri?>.tryLaunch(fileName: String): Boolean =
    try {
        launch(fileName)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

private fun Context.clipboardText(): String? =
    getSystemService<ClipboardManager>()
        ?.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(this)
        ?.toString()

private fun Resources.cookiesLeft(count: Int): String =
    getQuantityString(R.plurals.cookies_left, count, count)
