package app.brokoli5191.selkie.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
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
import app.brokoli5191.selkie.ui.sheet.StorageAccess
import app.brokoli5191.selkie.ui.sheet.rememberStorageAccess
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
internal fun FolderPage(navigator: Navigator, viewModel: FoldersViewModel = koinViewModel()) {
    val settings = koinInject<Settings>()
    val downloadSettings = koinInject<DownloadSettings>()
    val context = LocalContext.current
    val folders = viewModel.folders
    val state by folders.state.collectAsStateWithLifecycle()
    val storage = rememberStorageAccess()
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val fixes = rememberFolderFixes(folders, storage, apps)
    val actions =
        remember(folders, navigator, context, apps, fixes) {
            object : FolderActions, FolderFixes by fixes {
                override fun back() = navigator.back()

                override fun useUsual(use: FolderUse) {
                    folders.useUsual(use)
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

/**
 * Tries the [folders] whenever somebody comes back to Selkie, and lets them choose others with the
 * file picker of Android.
 */
@Composable
internal fun rememberFolderFixes(
    folders: FolderChoices,
    storage: StorageAccess,
    apps: OtherApps,
): FolderFixes {
    LifecycleResumeEffect(folders) {
        folders.check()
        onPauseOrDispose {}
    }
    // Selkie may be gone from memory while the picker is open.
    var chosenUse by rememberSaveable { mutableStateOf(FolderUse.Videos) }
    val picker =
        rememberLauncherForActivityResult(OpenDocumentTree()) { tree ->
            if (tree != null) folders.choose(chosenUse, tree)
        }
    val sdCardPicker =
        rememberLauncherForActivityResult(OpenDocumentTree()) { tree ->
            if (tree != null) folders.useSdCard(tree)
        }
    return remember(folders, storage, apps, picker, sdCardPicker) {
        object : FolderFixes {
            override fun choose(use: FolderUse) = storage.use {
                chosenUse = use
                val place = pickerLinkOf(folders.folder(use), folders.state.value.volumes)
                picker.openAt(place, apps)
            }

            override fun chooseOnSdCard() {
                val folder = folders.settings[Storage.SdCardFolder].ifEmpty { null }
                sdCardPicker.openAt(folder?.toUri(), apps)
            }

            override fun forgetRefused() = folders.forgetRefused()

            override fun allowAllFiles() = apps.askForAllFiles()
        }
    }
}

/** @param place where the picker shall begin, if it can */
private fun ManagedActivityResultLauncher<Uri?, Uri?>.openAt(place: Uri?, apps: OtherApps) {
    try {
        launch(place)
    } catch (_: ActivityNotFoundException) {
        apps.say(R.string.no_app_for_this)
    }
}

private val Context.asUri: Uri
    get() = Uri.fromParts("package", packageName, null)
