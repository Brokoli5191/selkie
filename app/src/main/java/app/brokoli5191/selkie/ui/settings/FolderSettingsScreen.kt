package app.brokoli5191.selkie.ui.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.Folders
import app.brokoli5191.selkie.storage.Volume
import app.brokoli5191.selkie.storage.nameOf
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.RowGroupScope
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.Tint
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.util.ProjectLinks

/** What can be done about folders besides changing the settings. */
interface FolderActions : FolderFixes {
    fun back()

    /** Goes back to the folder that Selkie takes by itself. */
    fun useUsual(use: FolderUse)

    /** Lets Android ask again about saving files, or shows its settings if it does not. */
    fun allowStorage()

    fun openPage(url: String)
}

/**
 * Where files go and what they are called.
 *
 * @param isStorageClosed whether the user does not let Selkie save anything
 * @param canAskAgain whether Android asks once more about that
 */
@Composable
fun FolderSettingsScreen(
    settings: Settings,
    downloadSettings: DownloadSettings,
    state: FoldersState,
    isStorageClosed: Boolean,
    actions: FolderActions,
    snackbars: SnackbarHostState = remember { SnackbarHostState() },
    canAskAgain: Boolean = false,
) {
    var editsTemplate by rememberSaveable { mutableStateOf(false) }
    val folders = downloadSettings.folders()
    val names = { use: FolderUse -> nameOf(downloadSettings.folder(use), state.volumes) }
    Screen(
        title = stringResource(R.string.settings_folders),
        onBack = actions::back,
        snackbars = snackbars,
    ) {
        if (isStorageClosed) {
            notice { PermissionNotice(canAskAgain, actions::allowStorage, it) }
        } else {
            folderNotice(settings, folders, state, names, actions)
        }
        group { typeRows(settings, folders, names, actions) }
        group { placeRows(settings, folders, state, actions) }
        heading(R.string.folder_subfolders)
        group { subfolderRows(settings, folders.placeOfVideos(settings, state.volumes)) }
        group { fileNameRows(settings, onEditTemplate = { editsTemplate = true }) }
    }
    if (editsTemplate) {
        NameTemplateDialog(
            settings = settings,
            onOpenDocs = { actions.openPage("${ProjectLinks.YT_DLP}#output-template") },
            onDismiss = { editsTemplate = false },
        )
    }
    state.refused?.let { refused ->
        RefusedFolderDialog(refused, refused.folder?.let { nameOf(it, state.volumes) }, actions)
    }
}

/** For example "Download/Selkie". */
internal fun Folders.placeOfVideos(settings: Settings, volumes: List<Volume>): String =
    when {
        settings[Storage.HiddenFolder] -> nameOf(hidden, volumes)
        sdCard != null -> nameOf(sdCard, volumes)
        else -> nameOf(video, volumes)
    }

private fun LazyListScope.notice(content: @Composable LazyItemScope.(Modifier) -> Unit) {
    item(key = "notice") { content(animatedItem().padding(bottom = 20.dp)) }
}

/** The first folder that files would go to although they cannot be saved there. */
private fun LazyListScope.folderNotice(
    settings: Settings,
    folders: Folders,
    state: FoldersState,
    names: (FolderUse) -> String,
    actions: FolderActions,
) {
    val sdCardProblem = state.sdCardProblem
    val use = usedFolders(settings, folders).find { it in state.problems }
    if (sdCardProblem != null && folders.sdCard != null && !settings[Storage.HiddenFolder]) {
        notice { SdCardNotice(sdCardProblem, actions::chooseOnSdCard, it) }
    } else if (use != null) {
        notice { FolderNotice(use, names(use), state.problems.getValue(use), actions, it) }
    }
}

/** The hidden folder and the one on the SD card take the place of those for each type. */
internal fun usedFolders(settings: Settings, folders: Folders): List<FolderUse> =
    FolderUse.entries.filter {
        if (it == FolderUse.Commands) settings[Behavior.Commands]
        else folders.sdCard == null && !settings[Storage.HiddenFolder]
    }

private fun RowGroupScope.typeRows(
    settings: Settings,
    folders: Folders,
    names: (FolderUse) -> String,
    actions: FolderActions,
) {
    val used = usedFolders(settings, folders)
    if (FolderUse.Videos !in used) {
        row(key = "everything") {
            TextRow(
                title = stringResource(R.string.folder_all_types),
                icon = R.drawable.ic_folder,
                text =
                    stringResource(
                        if (settings[Storage.HiddenFolder]) R.string.folder_all_hidden
                        else R.string.folder_all_on_sd_card,
                    ),
            )
        }
    }
    rows(used, key = { it.name }) { use ->
        val isUsual = settings[use.setting].isEmpty()
        ActionRow(
            title = stringResource(use.label),
            icon = use.icon,
            tint = Tint.entries[use.ordinal % Tint.entries.size],
            onClick = { actions.choose(use) },
            text = names(use),
            trailing =
                if (isUsual) null
                else {
                    { WayBack { actions.useUsual(use) } }
                },
        )
    }
}

@Composable
private fun WayBack(onClick: () -> Unit) {
    IconAction(R.drawable.ic_restart_alt, stringResource(R.string.folder_use_usual), onClick)
}

/** Places that everything can go to instead. */
private fun RowGroupScope.placeRows(
    settings: Settings,
    folders: Folders,
    state: FoldersState,
    actions: FolderActions,
) {
    val isHidden = settings[Storage.HiddenFolder]
    val sdCard = folders.sdCard
    // Most phones have no place for a card.
    if (state.hasSdCard || sdCard != null) {
        row(key = Storage.UseSdCard.key) {
            SwitchRow(
                title = stringResource(R.string.folder_use_sd_card),
                icon = R.drawable.ic_sd_card,
                checked = sdCard != null,
                onCheckedChange = {
                    val isReady =
                        settings[Storage.SdCardFolder].isNotEmpty() && state.sdCardProblem == null
                    if (it && !isReady) actions.chooseOnSdCard()
                    else settings[Storage.UseSdCard] = it
                },
                text = if (isHidden) stringResource(R.string.folder_hidden_counts) else null,
                enabled = !isHidden,
            )
        }
    }
    if (sdCard != null) {
        row(key = Storage.SdCardFolder.key) {
            ActionRow(
                title = stringResource(R.string.folder_sd_card_place),
                icon = R.drawable.ic_folder,
                onClick = actions::chooseOnSdCard,
                text = nameOf(sdCard, state.volumes),
                enabled = !isHidden,
            )
        }
    }
    row(key = Storage.HiddenFolder.key) {
        SwitchRow(
            title = stringResource(R.string.folder_hidden),
            icon = R.drawable.ic_visibility_off,
            checked = isHidden,
            onCheckedChange = { settings[Storage.HiddenFolder] = it },
            text = stringResource(R.string.folder_hidden_desc),
        )
    }
}

private fun RowGroupScope.subfolderRows(settings: Settings, place: String) {
    row(key = Storage.FolderPerWebsite.key) {
        SwitchRow(
            title = stringResource(R.string.folder_per_website),
            icon = R.drawable.ic_public,
            checked = settings[Storage.FolderPerWebsite],
            onCheckedChange = { settings[Storage.FolderPerWebsite] = it },
        )
    }
    row(key = Storage.FolderPerPlaylist.key) {
        SwitchRow(
            title = stringResource(R.string.folder_per_playlist),
            icon = R.drawable.ic_playlist_play,
            checked = settings[Storage.FolderPerPlaylist],
            onCheckedChange = { settings[Storage.FolderPerPlaylist] = it },
        )
    }
    row(key = "folder example") {
        val playlist = stringResource(R.string.folder_example_playlist)
        TextRow(
            title = stringResource(R.string.folder_example),
            icon = R.drawable.ic_visibility,
            text =
                exampleFolder(
                    place = place,
                    website = SAMPLE_WEBSITE.takeIf { settings[Storage.FolderPerWebsite] },
                    playlist = playlist.takeIf { settings[Storage.FolderPerPlaylist] },
                    isPlain = settings[Storage.PlainNames],
                ),
        )
    }
}

@get:DrawableRes
internal val FolderUse.icon: Int
    get() =
        when (this) {
            FolderUse.Videos -> R.drawable.ic_movie
            FolderUse.Audio -> R.drawable.ic_music_note
            FolderUse.Images -> R.drawable.ic_image
            FolderUse.Commands -> R.drawable.ic_terminal
        }

@get:StringRes
internal val FolderUse.label: Int
    get() =
        when (this) {
            FolderUse.Videos -> R.string.video
            FolderUse.Audio -> R.string.audio
            FolderUse.Images -> R.string.images
            FolderUse.Commands -> R.string.commands
        }
