package app.brokoli5191.selkie.ui.backup

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.backup.Backup
import app.brokoli5191.selkie.backup.BackupContent
import app.brokoli5191.selkie.backup.BackupDocuments
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.BackupSummary
import app.brokoli5191.selkie.backup.Backups
import app.brokoli5191.selkie.backup.LooseEnds
import app.brokoli5191.selkie.backup.RestoreMode
import app.brokoli5191.selkie.backup.canBeAdded
import app.brokoli5191.selkie.settings.SettingStore
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.settings.FolderChoices
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface RestoreState {
    data object Reading : RestoreState

    /** Somebody has to type the password first. */
    data class Locked(val isWrong: Boolean = false, val isOpening: Boolean = false) : RestoreState

    data class Unusable(val problem: BackupContent.Problem) : RestoreState

    data class Ready(
        /** In milliseconds since 1970, or 0 if nobody knows. */
        val createdAt: Long,
        val parts: Set<BackupPart>,
        val summary: BackupSummary,
        /**
         * What there is to choose from. There is only one way if nothing is here that could stay.
         */
        val modes: List<RestoreMode>,
        val mode: RestoreMode,
        /** Whether something is here that would be gone. */
        val replacesSomething: Boolean,
        val isRestoring: Boolean = false,
        /** Whether it has not worked. Then everything is as it was before. */
        val hasFailed: Boolean = false,
    ) : RestoreState

    data class Done(val mode: RestoreMode, val looseEnds: LooseEnds) : RestoreState
}

/**
 * @param appScope for work that has to be finished even if the user is gone already
 * @param foldersIn tries the folders in the settings of a backup
 * @param tellLater says on the main thread how it went if the page is gone by then
 */
class RestoreViewModel(
    file: Uri,
    private val appScope: CoroutineScope,
    private val backups: Backups,
    private val documents: BackupDocuments,
    private val foldersIn: (Settings, CoroutineScope) -> FolderChoices,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val tellLater: (wasRestored: Boolean) -> Unit = {},
) : ViewModel() {
    private val mutableState = MutableStateFlow<RestoreState>(RestoreState.Reading)
    val state: StateFlow<RestoreState> = mutableState.asStateFlow()

    private var reading: Job? = null
    private var locked: BackupContent.Locked? = null
    private var backup: Backup? = null
    private var settingTexts = SettingTexts()

    /** Null if there are no settings in the backup. There is an answer as soon as it is open. */
    var folders: FolderChoices? = null
        private set

    init {
        open(file)
    }

    /** Begins again with another file. */
    fun open(file: Uri) {
        reading?.cancel()
        mutableState.value = RestoreState.Reading
        reading = viewModelScope.launch { show(documents.read(file)) }
    }

    fun open(password: String) {
        val locked = locked ?: return
        mutableState.value = RestoreState.Locked(isOpening = true)
        reading = viewModelScope.launch {
            val content = withContext(dispatcher) { locked.open(password) }
            if (content == null) mutableState.value = RestoreState.Locked(isWrong = true)
            else show(content)
        }
    }

    private suspend fun show(content: BackupContent) {
        locked = content as? BackupContent.Locked
        mutableState.value =
            when (content) {
                is BackupContent.Locked -> RestoreState.Locked()
                is BackupContent.Problem -> RestoreState.Unusable(content)
                is BackupContent.Open -> prepare(content.backup)
            }
    }

    private suspend fun prepare(backup: Backup): RestoreState {
        if (backup.parts.isEmpty()) return RestoreState.Unusable(BackupContent.Problem.NoBackup)
        this.backup = backup
        folders =
            backup.settings?.let { saved ->
                settingTexts = SettingTexts(saved.texts)
                // Restoring waits for them, also when the page is gone.
                foldersIn(Settings(settingTexts), appScope)
            }
        val isNew = backups.create(backup.parts).isEmpty
        val modes =
            RestoreMode.entries.filter { mode ->
                mode == RestoreMode.Replace || !isNew && backup.parts.any { it.canBeAdded }
            }
        return RestoreState.Ready(
            createdAt = backup.createdAt,
            parts = backup.parts,
            summary = backup.summary(),
            modes = modes,
            mode = modes.first(),
            replacesSomething = !isNew,
        )
    }

    fun choose(mode: RestoreMode) {
        val ready = state.value as? RestoreState.Ready ?: return
        if (!ready.isRestoring) mutableState.value = ready.copy(mode = mode)
    }

    fun restore() {
        val ready = state.value as? RestoreState.Ready ?: return
        val backup = backup ?: return
        if (ready.isRestoring) return
        mutableState.value = ready.copy(isRestoring = true, hasFailed = false)
        val restoring = appScope.async {
            try {
                restore(backup, ready.mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("RestoreViewModel", "Could not restore the backup", e)
                null
            }
        }
        val showing = viewModelScope.launch {
            val looseEnds = restoring.await()
            mutableState.value =
                if (looseEnds == null) ready.copy(hasFailed = true)
                else RestoreState.Done(ready.mode, looseEnds)
        }
        showing.invokeOnCompletion { reason ->
            if (reason != null)
                appScope.launch(Dispatchers.Main) { tellLater(restoring.await() != null) }
        }
    }

    private suspend fun restore(backup: Backup, mode: RestoreMode): LooseEnds {
        folders?.run {
            // The last answer can be missing or out of date.
            check().join()
            giveUpProblems()
        }
        val settings = backup.settings?.copy(texts = settingTexts.all())
        return backups.restore(backup.copy(settings = settings), mode)
    }
}

/** The settings in a backup, so that somebody can change them before they count. */
private class SettingTexts(texts: Map<String, String> = emptyMap()) : SettingStore {
    private val texts = ConcurrentHashMap(texts)

    override fun read(key: String): String? = texts[key]

    override fun write(key: String, value: String?) {
        if (value == null) texts.remove(key) else texts[key] = value
    }

    fun all(): Map<String, String> = texts.toMap()
}
