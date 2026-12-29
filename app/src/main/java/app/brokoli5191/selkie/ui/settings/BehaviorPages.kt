package app.brokoli5191.selkie.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.Resources
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.net.LocalNetwork
import app.brokoli5191.selkie.service.toSizeText
import app.brokoli5191.selkie.settings.Languages
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.openAppSettings
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.component.textInClipboard
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Navigators
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page
import app.brokoli5191.selkie.ui.sheet.rememberLocalNetworkQuestion
import app.brokoli5191.selkie.ui.update.AppUpdateActions
import app.brokoli5191.selkie.ui.update.AppUpdateViewModel
import app.brokoli5191.selkie.ui.update.OfferActions
import app.brokoli5191.selkie.util.ProjectLinks
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

fun NavGraphBuilder.behaviorPages(navigators: Navigators) {
    page<Route.Downloads>(navigators) { DownloadsPage(it) }
    page<Route.Archive>(navigators) { ArchivePage(it) }
    page<Route.Network>(navigators) { navigator ->
        NetworkPage(navigator::back, onCookies = { navigator.open(Route.Cookies) })
    }
    page<Route.Updates>(navigators) { UpdatesPage(it) }
    page<Route.Language>(navigators) { LanguagePage(it) }
    page<Route.Troubleshooting>(navigators) { TroubleshootingPage(it) }
}

@Composable
private fun DownloadsPage(navigator: Navigator, settings: Settings = koinInject()) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val allowed = rememberOnResume(context::allowedByAndroid)
    // The page is resumed after the question, so it finds out about the answer by itself.
    val permission = rememberLauncherForActivityResult(RequestPermission()) {}
    val actions =
        remember(navigator, settings, apps, context, activity, permission) {
            DownloadsActions(navigator, settings, apps, context, activity, permission)
        }
    DownloadSettingsScreen(
        settings = settings,
        allowed = allowed,
        actions = actions,
        onAddTile =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                { context.offerTile(apps::say) }
            } else {
                null
            },
        snackbars = snackbars,
    )
}

private class DownloadsActions(
    private val navigator: Navigator,
    private val settings: Settings,
    private val apps: OtherApps,
    private val context: Context,
    private val activity: Activity?,
    private val permission: ManagedActivityResultLauncher<String, Boolean>,
) : DownloadSettingsActions {
    override fun back() = navigator.back()

    @SuppressLint("InlinedApi") // Older versions have no question, only the settings.
    override fun allowNotifications() {
        val question = Manifest.permission.POST_NOTIFICATIONS
        if (canAsk(question)) {
            settings[Memory.AskedForNotifications] = true
            permission.launch(question)
        } else {
            apps.start(context.notificationSettings())
        }
    }

    /** After two refusals, Android does not show the question any more. */
    private fun canAsk(question: String): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity != null &&
            (!settings[Memory.AskedForNotifications] ||
                ActivityCompat.shouldShowRequestPermissionRationale(activity, question))

    override fun openBackgroundLimits() = apps.start(context.backgroundSettings())

    override fun openArchive() = navigator.open(Route.Archive)
}

@Composable
private fun ArchivePage(navigator: Navigator, viewModel: ArchiveViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val news by viewModel.news.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    LifecycleStartEffect(viewModel) {
        viewModel.refresh()
        onStopOrDispose {}
    }
    LaunchedEffect(news) {
        news?.let {
            scope.launch { snackbars.showSnackbar(resources.describe(it)) }
            viewModel.onNewsShown()
        }
    }
    ArchiveScreen(
        state = state,
        onSearch = viewModel::search,
        onImport = {
            scope.launch {
                viewModel.import(withContext(Dispatchers.IO) { context.textInClipboard() })
            }
        },
        onRemove = viewModel::remove,
        onRemoveFound = viewModel::removeFound,
        onBack = navigator::back,
        snackbars = snackbars,
    )
}

private fun Resources.describe(news: ArchiveNews): String =
    when (news) {
        ArchiveNews.Failed -> getString(R.string.archive_not_changed)
        ArchiveNews.NoEntries -> getString(R.string.archive_no_entries)
        ArchiveNews.Imported(0) -> getString(R.string.command_nothing_new)
        is ArchiveNews.Imported ->
            getQuantityString(R.plurals.archive_imported, news.count, news.count)
    }

/** @param onCookies null if the way does not go on from here */
@Composable
internal fun NetworkPage(
    onBack: () -> Unit,
    onCookies: (() -> Unit)? = null,
    settings: Settings = koinInject(),
    localNetwork: LocalNetwork = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val askForLocalNetwork =
        rememberLocalNetworkQuestion(settings, context::openAppSettings, onAllowed = {})
    NetworkSettingsScreen(
        settings = settings,
        onBack = onBack,
        onCookies = onCookies,
        onProxyChosen = {
            scope.launch { if (localNetwork.needsPermissionForProxy()) askForLocalNetwork() }
        },
    )
}

@Composable
private fun UpdatesPage(
    navigator: Navigator,
    settings: Settings = koinInject(),
    appUpdate: AppUpdateViewModel = koinViewModel(),
    tools: ToolsViewModel = koinViewModel(),
) {
    val app by appUpdate.state.collectAsStateWithLifecycle()
    val ytDlp by tools.ytDlp.collectAsStateWithLifecycle()
    val galleryDl by tools.galleryDl.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val canInstall = rememberOnResume(context::canInstallApps)
    LaunchedEffect(appUpdate) { appUpdate.lookOnce() }
    val actions =
        remember(navigator, appUpdate, tools, apps, context) {
            val offer = OfferActions(appUpdate, apps, context, onSkipped = {})
            UpdateActions(navigator, appUpdate, tools, apps, offer)
        }
    UpdatesScreen(app, ytDlp, galleryDl, settings, canInstall, actions, snackbars)
}

private class UpdateActions(
    private val navigator: Navigator,
    private val app: AppUpdateViewModel,
    private val tools: ToolsViewModel,
    private val apps: OtherApps,
    offer: AppUpdateActions,
) : UpdatesActions, AppUpdateActions by offer {
    override fun back() = navigator.back()

    override fun lookForApp() = app.look()

    override fun offerPreReleases(isOn: Boolean) = app.offerPreReleases(isOn)

    override fun openPage(url: String) = apps.openPage(url)

    override fun update(tool: Tool) = tools.update(tool)

    override fun choose(channel: YtDlpChannel) = tools.choose(channel)

    override fun removeGalleryDl() = tools.removeGalleryDl()
}

@Composable
private fun LanguagePage(navigator: Navigator) {
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val languages = remember(context) { Languages.all(context) }
    val current = rememberOnResume { Languages.chosen }
    // Android needs a moment for the change.
    var chosen by remember(current) { mutableStateOf<Locale?>(current) }
    LanguageScreen(
        languages = languages,
        chosen = chosen,
        onChoose = {
            chosen = it
            Languages.chosen = it
        },
        onAndroidPage =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                { apps.start(context.languageSettings()) }
            } else {
                null
            },
        onBack = navigator::back,
        snackbars = snackbars,
    )
}

@Composable
private fun TroubleshootingPage(
    navigator: Navigator,
    settings: Settings = koinInject(),
    viewModel: TroubleshootingViewModel = koinViewModel(),
) {
    val leftovers by viewModel.leftovers.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val scope = rememberCoroutineScope()
    LifecycleStartEffect(viewModel) {
        viewModel.measure()
        onStopOrDispose {}
    }
    val actions =
        remember(navigator, viewModel, apps, snackbars, scope, context) {
            HelpActions(navigator, viewModel, apps, snackbars, scope, context)
        }
    TroubleshootingScreen(settings, leftovers, actions, snackbars)
}

private class HelpActions(
    private val navigator: Navigator,
    private val viewModel: TroubleshootingViewModel,
    private val apps: OtherApps,
    private val snackbars: SnackbarHostState,
    private val scope: CoroutineScope,
    private val context: Context,
) : TroubleshootingActions {
    override fun back() = navigator.back()

    override fun openUpdates() = navigator.open(Route.Updates)

    override fun openCookies() = navigator.open(Route.Cookies)

    override fun emptyCache() = free(viewModel::emptyCache)

    override fun deleteUnfinished() = free(viewModel::deleteUnfinished)

    /** @param delete returns the freed space in bytes */
    private fun free(delete: suspend () -> Long) {
        scope.launch {
            val size = delete().toSizeText(context)
            snackbars.showSnackbar(context.getString(R.string.freed_space, size))
        }
    }

    override fun copyVersions() = apps.copy(viewModel.versions(), R.string.info_copied)

    override fun reportWebsite() = apps.openPage("${ProjectLinks.YT_DLP}/issues")

    override fun reportApp() = apps.openPage(ProjectLinks.ISSUES)
}
