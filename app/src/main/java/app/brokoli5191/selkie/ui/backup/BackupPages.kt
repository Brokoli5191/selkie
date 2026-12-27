package app.brokoli5191.selkie.ui.backup

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.backup.BackupDocuments
import app.brokoli5191.selkie.backup.BackupFile
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.RestoreMode
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.SdCardProblem
import app.brokoli5191.selkie.storage.nameOf
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.settings.FolderChoices
import app.brokoli5191.selkie.ui.settings.FolderFixes
import app.brokoli5191.selkie.ui.settings.RefusedFolderDialog
import app.brokoli5191.selkie.ui.settings.rememberFolderFixes
import app.brokoli5191.selkie.ui.sheet.rememberStorageAccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

fun NavGraphBuilder.backupPages(navigator: Navigator) {
    composable<Route.Backup> { BackupPage(navigator) }
    composable<Route.Restore> { entry ->
        val file = entry.toRoute<Route.Restore>().file.toUri()
        RestorePage(navigator, koinViewModel { parametersOf(file) })
    }
}

@Composable
internal fun BackupPage(navigator: Navigator, viewModel: BackupViewModel = koinViewModel()) {
    val settings = koinInject<Settings>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.count()
        onStopOrDispose {}
    }
    val scope = rememberCoroutineScope()
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    // Android hands over the file before the page is in front again, and until then no other page
    // opens.
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(chosen) {
        chosen?.let { navigator.open(Route.Restore(it)) }
        chosen = null
        onPauseOrDispose {}
    }
    val toRestore = rememberBackupPicker(apps) { chosen = it.toString() }
    val place =
        rememberLauncherForActivityResult(CreateDocument(BackupDocuments.MIME_TYPE)) { document ->
            if (document != null) {
                scope.launch {
                    val isSaved = viewModel.saveTo(document)
                    apps.say(if (isSaved) R.string.backup_saved else R.string.backup_not_saved)
                }
            }
        }
    val actions =
        remember(viewModel, navigator, apps, place) {
            object : BackupActions {
                override fun back() = navigator.back()

                override fun restore() = toRestore()

                override fun save(parts: Set<BackupPart>, password: String?) {
                    viewModel.prepare(parts, password)
                    place.launchOr(apps, backupName(Date()))
                }
            }
        }
    BackupScreen(settings, state, actions, snackbars)
}

@Composable
internal fun RestorePage(navigator: Navigator, viewModel: RestoreViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val ready = state as? RestoreState.Ready
    val folders = viewModel.folders?.takeIf { ready?.mode == RestoreMode.Replace }
    val broken = folders?.let { rememberBrokenFolders(it, apps) }
    val chooseFile = rememberBackupPicker(apps) { viewModel.open(it) }
    val fixes by rememberUpdatedState(broken?.fixes)
    val actions =
        remember(viewModel, navigator) {
            object : RestoreActions {
                override fun back() = navigator.back()

                override fun chooseFile() = chooseFile()

                override fun open(password: String) = viewModel.open(password)

                override fun choose(mode: RestoreMode) = viewModel.choose(mode)

                override fun chooseFolder(use: FolderUse) {
                    fixes?.choose(use)
                }

                override fun chooseOnSdCard() {
                    fixes?.chooseOnSdCard()
                }

                override fun restore() = viewModel.restore()

                override fun signIn(address: String) = navigator.open(Route.SignIn(address))

                override fun openNetwork() = navigator.open(Route.Network)

                override fun finish() = navigator.home()
            }
        }
    RestoreScreen(
        state = state,
        brokenFolders = broken?.folders.orEmpty(),
        sdCardProblem = broken?.sdCardProblem,
        actions = actions,
        snackbars = snackbars,
    )
}

private class BrokenFolders(
    val folders: List<BrokenFolder>,
    val sdCardProblem: SdCardProblem?,
    val fixes: FolderFixes,
)

/** Tries the folders in a backup and lets somebody choose others for those that do not work. */
@Composable
private fun rememberBrokenFolders(choices: FolderChoices, apps: OtherApps): BrokenFolders {
    val state by choices.state.collectAsStateWithLifecycle()
    val fixes = rememberFolderFixes(choices, rememberStorageAccess(), apps)
    state.refused?.let { refused ->
        val name = refused.folder?.let { nameOf(it, state.volumes) }
        RefusedFolderDialog(refused, name, fixes)
    }
    val folders =
        choices.brokenOnes().map { use ->
            val name = nameOf(choices.folder(use), state.volumes)
            BrokenFolder(use, name, state.problems.getValue(use))
        }
    return BrokenFolders(folders, choices.sdCardProblem(), fixes)
}

/** Asks for a backup with the file picker of Android. */
@Composable
internal fun rememberBackupPicker(apps: OtherApps, onChosen: (Uri) -> Unit): () -> Unit {
    val picker =
        rememberLauncherForActivityResult(OpenDocument()) { document ->
            if (document != null) onChosen(document)
        }
    // Each app that offers files has another type for one that it does not know.
    return { picker.launchOr(apps, arrayOf("*/*")) }
}

/** Says it if there is no app to choose a file with. */
private fun <I> ManagedActivityResultLauncher<I, *>.launchOr(apps: OtherApps, input: I) {
    try {
        launch(input)
    } catch (_: ActivityNotFoundException) {
        apps.say(R.string.no_app_for_this)
    }
}

/** For example "Selkie-2026-12-27.selkie", which every language and every system can sort. */
internal fun backupName(date: Date): String {
    val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(date)
    return "Selkie-$day.${BackupFile.EXTENSION}"
}
