package app.brokoli5191.selkie.ui.sheet

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.cookies.loginPageOf
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.Shortage
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.links.linksInClipboard
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.component.experimental.SheetScope
import app.brokoli5191.selkie.ui.component.heightMotion
import app.brokoli5191.selkie.ui.component.openAppSettings
import app.brokoli5191.selkie.ui.component.openPage
import app.brokoli5191.selkie.ui.component.openStorageSettings
import app.brokoli5191.selkie.ui.cookies.SignInPage
import app.brokoli5191.selkie.ui.format.FormatScreen
import app.brokoli5191.selkie.ui.navigation.OverlayPages
import app.brokoli5191.selkie.ui.playlist.PlaylistScreen
import app.brokoli5191.selkie.ui.settings.NetworkPage
import app.brokoli5191.selkie.ui.sheet.SheetState.Step
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.util.ProjectLinks

/**
 * The way from links to downloads: a sheet, pages for those who want to choose more exactly, and
 * the built-in browser. It lies on top of whatever the window shows.
 *
 * @param onClosed called when there is nothing left to see
 */
@Composable
fun DownloadFlow(viewModel: SheetViewModel, settings: Settings, onClosed: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val isSettingUp by viewModel.isSettingUp.collectAsStateWithLifecycle(initialValue = false)
    // The sheet has a place for a notice about it, the pages do not.
    var isRefused by rememberSaveable { mutableStateOf(false) }
    val storage =
        rememberStorageAccess(viewModel.waitingForStorage) { isGranted ->
            isRefused = !isGranted && !viewModel.state.value.step.isOnSheet
        }
    val context = LocalContext.current
    fun leave() {
        viewModel.close()
        onClosed()
    }
    val free by viewModel.freeSpace.collectAsStateWithLifecycle()
    // Whoever comes back may have made room in the meantime.
    LifecycleResumeEffect(viewModel, state.opening) {
        viewModel.lookForSpace()
        onPauseOrDispose {}
    }
    val messages = remember { SnackbarHostState() }
    val open = rememberFileOpener(messages, ::leave)
    val askForLocalNetwork =
        rememberLocalNetworkQuestion(
            settings = settings,
            openSettings = context::openAppSettings,
            onAllowed = { viewModel.fix(Remedy.Retry) },
        )
    val openStorageSettings =
        rememberWayToSettings(
            open = context::openStorageSettings,
            onReturn = { viewModel.fix(Remedy.Retry) },
        )
    fun fix(remedy: Remedy) {
        when (remedy) {
            Remedy.SignIn -> viewModel.showSignIn()
            Remedy.FreeSpace -> openStorageSettings()
            Remedy.AllowLocalNetwork -> askForLocalNetwork()
            Remedy.ChangeProxy -> viewModel.showNetwork()
            Remedy.DownloadSelkie -> context.openPage(ProjectLinks.RELEASES)
            else -> viewModel.fix(remedy)
        }
    }

    if (state.step.isOnSheet) {
        // Another app can share the next link while the sheet for the last one slides out.
        key(state.opening) {
            val opening = state.opening
            fun leaveSheet() {
                val now = viewModel.state.value
                // The sheet also disappears when one of the pages takes its place.
                if (now.step.isOnSheet && now.opening == opening) leave()
            }
            Sheet(onClosed = ::leaveSheet) { sheet ->
                LeaveWhenDone(state, settings, leave = sheet::close)
                val obstacle by viewModel.obstacle.collectAsStateWithLifecycle(initialValue = null)
                val actions =
                    remember(viewModel, settings, storage, sheet, open) {
                        Actions(viewModel, settings, storage, sheet, context, ::fix, open)
                    }
                SheetSteps(
                    state = state,
                    settings = settings,
                    templates = templates.orEmpty(),
                    willFit = viewModel.willTakeSuggestion(state),
                    isStorageClosed = storage.isDenied,
                    actions = actions,
                    obstacle = obstacle,
                    isSettingUp = isSettingUp,
                    canAskAgain = storage.canAskAgain,
                    shortage = viewModel.shortageOf(state, free),
                )
            }
        }
    } else {
        LeaveWhenDone(state, settings, ::leave)
    }

    OverlayPages(
        page = state.takeIf { !it.step.isOnSheet && it.step != Step.Closed && !it.isDone },
        key = SheetState::step,
        onBack = viewModel::back,
    ) { page ->
        when (page.step) {
            Step.Formats ->
                AnswerPage(
                    title = R.string.format_selection,
                    answer = page.answer,
                    onFix = ::fix,
                    onBack = viewModel::back,
                    isSettingUp = isSettingUp,
                ) {
                    if (it is Answer.Media) {
                        FormatScreen(
                            info = it.info,
                            kind = page.kind,
                            settings = settings,
                            onDownload = { choice -> storage.use { viewModel.download(choice) } },
                            onBack = viewModel::back,
                            willFit = viewModel.willTakeSuggestion(page),
                            shortageOf = { choice -> viewModel.shortageOf(page, choice, free) },
                        )
                    }
                }

            Step.SignIn ->
                SignInPage(
                    url = loginPageOf(page.links.first()),
                    onDone = viewModel::signedIn,
                    onBack = viewModel::back,
                )

            Step.Network -> NetworkPage(onBack = viewModel::back)
            else ->
                AnswerPage(
                    title = R.string.choose_videos,
                    answer = page.playlist,
                    onFix = ::fix,
                    onBack = viewModel::back,
                    isSettingUp = isSettingUp,
                ) {
                    if (it is Answer.Playlist) {
                        val saved =
                            remember(page.copies, it.playlist) { page.savedVideosOf(it.playlist) }
                        PlaylistScreen(
                            playlist = it.playlist,
                            chosen = it.chosen,
                            onChoose = viewModel::choose,
                            onDownload = { positions ->
                                storage.use { viewModel.download(positions) }
                            },
                            onBack = viewModel::back,
                            saved = saved,
                            images =
                                page.withImages
                                    ?.takeIf { page.isAboutPlaylist }
                                    ?.count(MediaType.Image) ?: 0,
                            onAddImages = viewModel::showImages,
                        )
                    }
                }
        }
    }
    SheetMessage(messages)
    if (isRefused) {
        StorageDialog(
            canAskAgain = storage.canAskAgain,
            onAllow = {
                isRefused = false
                storage.use {}
            },
            onDismiss = { isRefused = false },
        )
    }
}

private val Step.isOnSheet: Boolean
    get() = this == Step.Links || this == Step.Options

@Composable
private fun LeaveWhenDone(state: SheetState, settings: Settings, leave: () -> Unit) {
    val askAndLeave = rememberNotificationQuestion(settings, then = leave)
    LaunchedEffect(state.isDone) {
        if (state.isDone) {
            if (state.hasDownloads) askAndLeave() else leave()
        }
    }
}

/** Android keeps Selkie from saving files, and that is why nothing happens. */
@Composable
private fun StorageDialog(canAskAgain: Boolean, onAllow: () -> Unit, onDismiss: () -> Unit) {
    CardDialog(
        title = stringResource(R.string.problem_folder),
        onDismiss = onDismiss,
        confirm = PairedAction(allowText(canAskAgain), onClick = onAllow),
    ) {
        Text(
            text = stringResource(R.string.storage_permission_missing),
            modifier = Modifier.verticalScroll(rememberScrollState()),
        )
    }
}

private enum class Page {
    Links,
    Options,
    Images,
}

private val SheetState.page: Page
    get() =
        when {
            step == Step.Links -> Page.Links
            answer is Answer.Images && kind != DownloadKind.Command -> Page.Images
            else -> Page.Options
        }

/** What is on the sheet. It grows and shrinks with the page. */
@Composable
internal fun SheetSteps(
    state: SheetState,
    settings: Settings,
    templates: List<CommandTemplate>,
    willFit: Boolean,
    isStorageClosed: Boolean,
    actions: SheetActions,
    obstacle: TaskState.Reason? = null,
    isSettingUp: Boolean = false,
    canAskAgain: Boolean = false,
    shortage: Shortage? = null,
) {
    val motion = curves
    val height = heightMotion<IntSize>()
    AnimatedContent(
        // What disappears keeps what it has shown until then.
        targetState = state,
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec())
                .togetherWith(fadeOut(motion.fastEffectsSpec()))
                .using(SizeTransform(clip = false) { _, _ -> height })
        },
        // The button is at the same place in all of them.
        contentAlignment = Alignment.BottomCenter,
        contentKey = SheetState::page,
    ) { shown ->
        when (shown.page) {
            Page.Links -> LinksStep(shown.links, settings[Memory.SavedLinks], actions)
            Page.Images ->
                ImagesStep(
                    answer = shown.answer as Answer.Images,
                    savedFile = shown.savedFile,
                    isUnderWay = shown.isUnderWay,
                    settings = settings,
                    isStorageClosed = isStorageClosed,
                    actions = actions,
                    obstacle = obstacle,
                    canAskAgain = canAskAgain,
                    shortage = shortage,
                )

            Page.Options ->
                OptionsStep(
                    state = shown,
                    settings = settings,
                    templates = templates,
                    willFit = willFit,
                    isStorageClosed = isStorageClosed,
                    actions = actions,
                    obstacle = obstacle,
                    isSettingUp = isSettingUp,
                    canAskAgain = canAskAgain,
                    shortage = shortage,
                )
        }
    }
}

private class Actions(
    private val viewModel: SheetViewModel,
    private val settings: Settings,
    private val storage: StorageAccess,
    private val sheet: SheetScope,
    private val context: Context,
    private val fix: (Remedy) -> Unit,
    private val open: (String) -> Unit,
) : SheetActions {
    override fun paste(): List<String> = context.linksInClipboard()

    override fun take(links: List<String>) = viewModel.take(links)

    override fun forget(link: String) {
        settings[Memory.SavedLinks] -= link
    }

    override fun editLinks() = viewModel.editLinks()

    override fun remove(link: String) = viewModel.remove(link)

    override fun choose(kind: DownloadKind) = viewModel.choose(kind)

    override fun fix(remedy: Remedy) {
        // These are pages of their own.
        val leaves = remedy == Remedy.SignIn || remedy == Remedy.ChangeProxy
        if (leaves) sheet.close { fix.invoke(remedy) } else fix.invoke(remedy)
    }

    override fun toggle(part: PostPart) = viewModel.toggle(part)

    override fun toggleAll() = viewModel.toggleAll()

    override fun showImages() = viewModel.showImages()

    override fun showFormats() = sheet.close(viewModel::showFormats)

    override fun showPlaylist() = sheet.close(viewModel::showPlaylist)

    override fun allow(consent: Consent) = viewModel.allow(consent)

    override fun download() = storage.use(viewModel::download)

    override fun open(file: String) = open.invoke(file)

    override fun saveForLater() {
        viewModel.saveForLater()
        Toast.makeText(context, R.string.link_saved, Toast.LENGTH_SHORT).show()
    }

    override fun allowStorage() = storage.use {}

    override fun openStorageSettings() = context.openStorageSettings()
}
