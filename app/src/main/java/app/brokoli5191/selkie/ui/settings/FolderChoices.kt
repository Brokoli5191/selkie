package app.brokoli5191.selkie.ui.settings

import android.net.Uri
import androidx.core.net.toUri
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Setting
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.Storage
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.storage.FolderAccess
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.SdCardProblem
import app.brokoli5191.selkie.storage.Volume
import app.brokoli5191.selkie.storage.folderOf
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a page about folders has to know besides the settings. */
data class FoldersState(
    val volumes: List<Volume>,
    /** Those in which nothing can be saved, whether files go there now or not. */
    val problems: Map<FolderUse, FolderProblem> = emptyMap(),
    val sdCardProblem: SdCardProblem? = null,
    /** The last choice if it did not work. */
    val refused: RefusedFolder? = null,
) {
    val hasSdCard: Boolean
        get() = volumes.any { !it.isPhone }
}

/** @param folder null if it has no path */
data class RefusedFolder(val use: FolderUse, val folder: File?, val problem: FolderProblem)

/**
 * Tries the folders in some [settings] and changes them.
 *
 * @param settings those of this phone or, before it is restored, those in a backup
 * @param history tells which files are still known
 */
class FolderChoices(
    val settings: Settings,
    private val downloadSettings: DownloadSettings,
    private val access: FolderAccess,
    private val history: Flow<List<HistoryEntry>>,
    private val scope: CoroutineScope,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** One thing after the other, otherwise the answer to an old question could come last. */
    private val oneByOne = dispatcher.limitedParallelism(1)

    private val mutableState = MutableStateFlow(FoldersState(listOf(access.phone)))
    val state: StateFlow<FoldersState> = mutableState.asStateFlow()

    /**
     * Tries every folder again. The user may have taken out the card or allowed something in the
     * settings of Android.
     */
    fun check(): Job = inBackground {
        val refused = state.value.refused
        if (refused?.folder != null && problemOf(refused.folder, refused.use) == null) {
            accept(refused.folder, refused.use)
        }
        look()
    }

    /** Uses a folder if files can really be saved there, otherwise the state says why not. */
    fun choose(use: FolderUse, tree: Uri) = inBackground {
        val folder = folderOf(tree, access.volumes())
        val problem = if (folder == null) FolderProblem.WithoutPath else problemOf(folder, use)
        if (problem != null) {
            mutableState.update { it.copy(refused = RefusedFolder(use, folder, problem)) }
        } else if (folder != null) {
            accept(folder, use)
        }
        look()
    }

    private fun accept(folder: File, use: FolderUse) {
        settings[use.setting] = if (folder == downloadSettings.usualFolder(use)) "" else folder.path
        forgetRefused()
    }

    fun forgetRefused() = mutableState.update { it.copy(refused = null) }

    fun useUsual(use: FolderUse) = inBackground {
        settings[use.setting] = ""
        look()
    }

    fun folder(use: FolderUse): File = downloadSettings.folder(use)

    /** What is wrong with the folders that somebody has chosen, as far as files go there. */
    fun brokenOnes(state: FoldersState = this.state.value): Map<FolderUse, FolderProblem> {
        val folders = downloadSettings.folders()
        // Without the card everything goes to the folders for each type, so they have to work too.
        val withoutCard = sdCardProblem(state) != null
        val used = usedFolders(settings, if (withoutCard) folders.copy(sdCard = null) else folders)
        // Without a folder of their own, commands save where videos would go otherwise.
        val isShared = FolderUse.Commands in used && settings[Storage.CommandFolder].isEmpty()
        return state.problems.filterKeys {
            val isUsed = it in used || it == FolderUse.Videos && isShared
            isUsed && settings[it.setting].isNotEmpty()
        }
    }

    /** Null if files go somewhere else anyway. */
    fun sdCardProblem(state: FoldersState = this.state.value): SdCardProblem? =
        state.sdCardProblem.takeIf {
            settings[Storage.UseSdCard] && !settings[Storage.HiddenFolder]
        }

    /** Gives up the folders with these problems. The usual ones take their place. */
    fun giveUpProblems() {
        val broken = brokenOnes().keys
        if (sdCardProblem() != null) {
            settings[Storage.UseSdCard] = false
            settings[Storage.SdCardFolder] = ""
        }
        broken.forEach { settings[it.setting] = "" }
    }

    /** From now on everything goes to this folder on the SD card. */
    fun useSdCard(tree: Uri) = inBackground {
        val old = settings[Storage.SdCardFolder]
        access.keep(tree)
        settings[Storage.SdCardFolder] = tree.toString()
        settings[Storage.UseSdCard] = true
        look()
        if (old.isNotEmpty() && old != tree.toString() && !hasDownloadsIn(old)) {
            access.giveBack(old.toUri())
        }
    }

    /** Without the permission for their folder, nobody could open or delete them any more. */
    private suspend fun hasDownloadsIn(tree: String): Boolean =
        history.first().any { entry -> entry.files.any { it.path.startsWith("$tree/document/") } }

    private fun problemOf(folder: File, use: FolderUse): FolderProblem? =
        access.problemOf(folder, use, settings.subtitlesNextTo(use))

    private fun look() {
        val volumes = access.volumes()
        val problems = buildMap {
            for (use in FolderUse.entries) {
                problemOf(downloadSettings.folder(use), use)?.let { put(use, it) }
            }
        }
        val sdCard = settings[Storage.SdCardFolder].takeIf(String::isNotEmpty)?.toUri()
        val sdCardProblem = sdCard?.let(access::problemOf)
        mutableState.update {
            it.copy(volumes = volumes, problems = problems, sdCardProblem = sdCardProblem)
        }
    }

    private fun inBackground(work: suspend CoroutineScope.() -> Unit): Job =
        scope.launch(oneByOne, block = work)
}

private val FolderUse.type: MediaType?
    get() =
        when (this) {
            FolderUse.Videos -> MediaType.Video
            FolderUse.Audio -> MediaType.Audio
            FolderUse.Images -> MediaType.Image
            FolderUse.Commands -> null
        }

/**
 * The extension of the subtitles that lie next to the files, or null if there are none. Since
 * version 11, Android does not take them in every folder that takes videos.
 */
private fun Settings.subtitlesNextTo(use: FolderUse): String? {
    val areFiles =
        when (use) {
            FolderUse.Videos -> subtitlePlace != SubtitlePlace.Video
            FolderUse.Audio -> true
            FolderUse.Images,
            FolderUse.Commands -> false
        }
    return if (areFiles && this[Subtitles.IsOn]) this[Subtitles.Conversion].format ?: "vtt"
    else null
}

internal val FolderUse.setting: Setting<String>
    get() = type?.let(DownloadSettings::folderSetting) ?: Storage.CommandFolder

internal fun DownloadSettings.folder(use: FolderUse): File =
    use.type?.let { folders().of(it) } ?: commandFolder()

/** Commands take the folder for videos if they have none of their own. */
private fun DownloadSettings.usualFolder(use: FolderUse): File =
    use.type?.let(DownloadSettings::defaultFolder) ?: folder(FolderUse.Videos)
