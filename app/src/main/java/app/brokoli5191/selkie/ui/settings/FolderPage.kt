package app.brokoli5191.selkie.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.annotation.RequiresApi
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.pickerLinkOf
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.sheet.rememberStorageAccess
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
internal fun FolderPage(navigator: Navigator, viewModel: FoldersViewModel = koinViewModel()) {
    val settings = koinInject<Settings>()
    val downloadSettings = koinInject<DownloadSettings>()
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.check()
        onPauseOrDispose {}
    }

    // Selkie may be gone from memory while the picker is open.
    var chosenUse by rememberSaveable { mutableStateOf(FolderUse.Videos) }
    val picker =
        rememberLauncherForActivityResult(OpenDocumentTree()) { tree ->
            if (tree != null) viewModel.choose(chosenUse, tree)
        }
    val sdCardPicker =
        rememberLauncherForActivityResult(OpenDocumentTree()) { tree ->
            if (tree != null) viewModel.useSdCard(tree)
        }
    val storage = rememberStorageAccess()
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val actions =
        remember(viewModel, navigator, context, storage, apps, picker, sdCardPicker) {
            object : FolderActions {
                override fun back() = navigator.back()

                override fun choose(use: FolderUse) = storage.use {
                    chosenUse = use
                    val folder = downloadSettings.folder(use)
                    picker.openAt(pickerLinkOf(folder, viewModel.state.value.volumes), apps)
                }

                override fun useUsual(use: FolderUse) = viewModel.useUsual(use)

                override fun chooseOnSdCard() {
                    val folder = settings[Storage.SdCardFolder].ifEmpty { null }
                    sdCardPicker.openAt(folder?.toUri(), apps)
                }

                override fun forgetRefused() = viewModel.forgetRefused()

                override fun allowAllFiles() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        context.askForAllFiles(apps)
                    }
                }

                override fun openAndroidSettings() =
                    apps.start(
                        Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, context.asUri),
                    )

                override fun openPage(url: String) = apps.openPage(url)
            }
        }

    FolderSettingsScreen(
        settings = settings,
        downloadSettings = downloadSettings,
        state = state,
        isStorageClosed = storage.isDenied,
        actions = actions,
        snackbars = snackbars,
    )
}

/** @param place where the picker shall begin, if it can */
private fun ManagedActivityResultLauncher<Uri?, Uri?>.openAt(place: Uri?, apps: OtherApps) {
    try {
        launch(place)
    } catch (_: ActivityNotFoundException) {
        apps.say(R.string.no_app_for_this)
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private fun Context.askForAllFiles(apps: OtherApps) {
    try {
        startActivity(
            Intent(AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, asUri),
        )
    } catch (_: ActivityNotFoundException) {
        // Some phones only have the list of all apps.
        apps.start(Intent(AndroidSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}

private val Context.asUri: Uri
    get() = Uri.fromParts("package", packageName, null)
