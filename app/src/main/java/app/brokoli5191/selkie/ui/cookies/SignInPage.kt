package app.brokoli5191.selkie.ui.cookies

import android.content.ActivityNotFoundException
import android.content.Context
import android.view.View
import android.view.WindowManager.LayoutParams
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.withResumed
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ConfirmDialog
import app.brokoli5191.selkie.ui.theme.isDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The built-in browser, in which somebody signs in to a website so that downloads can use the
 * login. It needs nothing around it but Koin, so it can also lie on top of everything else in a
 * window.
 *
 * Going back leads through the pages of the browser. When there is none left, it is up to whoever
 * shows this page, so that Android can already show what comes next.
 *
 * @param url the page where it starts. Without encryption it is opened with it.
 * @param onDone the login is saved and in use
 * @param onBack somebody closes the browser, or there is no login
 */
@Composable
fun SignInPage(url: String, onDone: () -> Unit, onBack: () -> Unit) {
    val viewModel =
        koinViewModel<SignInViewModel>(
            viewModelStoreOwner = rememberViewModelStoreOwner(),
            key = url,
        ) {
            parametersOf(url)
        }
    val browser = viewModel.browser
    val activity = LocalContext.current
    val isDark = MaterialTheme.colorScheme.isDark
    val themed = remember(activity, isDark) { activity.inTheme(isDark) }
    // Creating a WebView takes so long that the page would stumble on its way in.
    LifecycleResumeEffect(browser, themed) {
        browser.start(themed)
        onPauseOrDispose {}
    }
    LifecycleStartEffect(browser) {
        browser.resume()
        onStopOrDispose { viewModel.onHidden() }
    }
    KeepWindowInPlace()

    val currentOnDone by rememberUpdatedState(onDone)
    val currentOnBack by rememberUpdatedState(onBack)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val actions =
        remember(viewModel, themed, lifecycle, scope) {
            BrowserActions(
                viewModel = viewModel,
                context = themed,
                lifecycle = lifecycle,
                scope = scope,
                onDone = { currentOnDone() },
                onBack = { currentOnBack() },
            )
        }
    SignInScreen(
        page = browser.page,
        canFinish = browser.visited.isNotEmpty() && !actions.isFinishing,
        actions = actions,
    ) {
        browser.window?.let { window -> key(window, themed) { BrowserView(window, themed) } }
    }
    BackHandler(enabled = browser.canGoBack) { browser.goBack() }
    browser.linkToOtherApp?.let { link ->
        ConfirmDialog(
            title = stringResource(R.string.cookies_other_app_title),
            text = stringResource(R.string.cookies_other_app_text, browser.page.host),
            action = stringResource(R.string.open),
            onConfirm = { actions.openInOtherApp(link) },
            onDismiss = { browser.linkToOtherApp = null },
        )
    }
}

/**
 * The page makes room for the keyboard by itself. Without this, Android would move the window
 * instead, and before version 11 it would not even say how much room the keyboard needs.
 */
@Composable
private fun KeepWindowInPlace() {
    val dialog = LocalView.current.parent as? DialogWindowProvider
    val window = dialog?.window ?: LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val before = window.attributes.softInputMode
        // The replacement does not exist in older versions of Android.
        @Suppress("DEPRECATION") window.setSoftInputMode(LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { window.attributes = window.attributes.apply { softInputMode = before } }
    }
}

@Composable
private fun BrowserView(window: BrowserWindow, context: Context) {
    AndroidView(
        factory = { window.attach(context) },
        modifier = Modifier.fillMaxSize(),
        onRelease = { window.detach(context) },
        update = { view ->
            // An error message of the browser is covered by one of Selkie, so nobody shall hear it.
            view.importantForAccessibility =
                if (window.page.problem == null) View.IMPORTANT_FOR_ACCESSIBILITY_YES
                else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        },
    )
}

private class BrowserActions(
    private val viewModel: SignInViewModel,
    private val context: Context,
    private val lifecycle: Lifecycle,
    private val scope: CoroutineScope,
    private val onDone: () -> Unit,
    private val onBack: () -> Unit,
) : SignInActions {
    var isFinishing by mutableStateOf(false)
        private set

    override fun close() = onBack()

    override fun reload() = viewModel.browser.reload()

    override fun tryAgain() = viewModel.browser.tryAgain(context)

    override fun finish() {
        if (isFinishing) return
        isFinishing = true
        scope.launch {
            val result = viewModel.finish()
            say(result.message)
            // Pages do not change while the app is in the background.
            lifecycle.withResumed {
                if (result == SignInResult.NoCookies) onBack() else onDone()
            }
        }
    }

    fun openInOtherApp(link: String) {
        val intent = intentFor(link) ?: return say(R.string.no_app_for_this)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            say(R.string.no_app_for_this)
        } catch (_: SecurityException) {
            // The app does not want to be opened by others.
            say(R.string.no_app_for_this)
        }
    }

    /** The page is gone when somebody reads it, so it cannot be a part of the page. */
    private fun say(@StringRes text: Int) =
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
}
