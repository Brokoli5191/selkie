package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.media.decodesAv1
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.storage.DeviceFolderAccess
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Navigators
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

fun NavGraphBuilder.settingsPages(navigators: Navigators) {
    page<Route.Settings>(navigators) { SettingsPage(it) }
    page<Route.Format>(navigators) { FormatPage(it) }
    page<Route.Subtitles>(navigators) { SubtitlePage(it) }
    page<Route.Folders>(navigators) { FolderPage(it) }
    page<Route.Appearance>(navigators) { navigator ->
        AppearanceScreen(
            settings = koinInject<Settings>(),
            onBack = navigator::back,
            onLanguage = { navigator.open(Route.Language) },
        )
    }
}

@Composable
private fun SettingsPage(navigator: Navigator) {
    val settings = koinInject<Settings>()
    val folders = koinInject<DownloadSettings>().folders()
    val context = LocalContext.current
    val access = remember(context) { DeviceFolderAccess(context) }
    // Only for the names of folders on an SD card.
    val volumes by
        produceState(listOf(access.phone), access) {
            value = withContext(Dispatchers.IO) { access.volumes() }
        }
    SettingsScreen(
        settings = settings,
        place =
            if (settings[Storage.HiddenFolder]) stringResource(R.string.folder_hidden)
            else folders.placeOfVideos(settings, volumes),
        version = BuildConfig.VERSION_NAME,
        navigator = navigator,
    )
}

@Composable
private fun FormatPage(navigator: Navigator) {
    val downloadSettings = koinInject<DownloadSettings>()
    // Asking Android about its codecs takes a moment.
    val hasAv1 by produceState(false) { value = withContext(Dispatchers.IO) { decodesAv1 } }
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    FormatSettingsScreen(
        settings = koinInject<Settings>(),
        startText = { downloadSettings.preferences(MediaType.Video).sortingToStartFrom(hasAv1) },
        onOpenPage = apps::openPage,
        onBack = navigator::back,
        snackbars = snackbars,
    )
}

@Composable
private fun SubtitlePage(navigator: Navigator) {
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    SubtitleSettingsScreen(
        settings = koinInject<Settings>(),
        onOpenPage = apps::openPage,
        onBack = navigator::back,
        snackbars = snackbars,
    )
}
