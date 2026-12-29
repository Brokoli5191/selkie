package app.brokoli5191.selkie.ui.backup

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.backup.BackupDocuments
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.BackupSummary
import app.brokoli5191.selkie.backup.Backups
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupState(
    /** What there is to save, or null until it has been counted. */
    val summary: BackupSummary? = null,
    val isSaving: Boolean = false,
)

/** What has become of a backup. */
enum class SavingResult {
    Saved,
    /** There is no place for it, or nobody may write there. */
    Failed,
    /** Android has ended Selkie in the meantime, and passwords are kept nowhere. */
    PasswordGone,
}

/**
 * @param appScope for work that has to be finished even if the user is gone already
 * @param kept what is still there if Android ends Selkie while the picker for files is open
 */
class BackupViewModel(
    private val appScope: CoroutineScope,
    private val backups: Backups,
    private val documents: BackupDocuments,
    private val kept: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = mutableState.asStateFlow()

    /** Only here. Everything else that was prepared is [kept]. */
    private var password: String? = null

    /** Something may have been downloaded in the meantime. */
    fun count() {
        viewModelScope.launch {
            val summary = backups.create(BackupPart.entries.toSet()).summary()
            mutableState.update { it.copy(summary = summary) }
        }
    }

    /** @param password null if everybody may open the backup */
    fun prepare(parts: Set<BackupPart>, password: String?) {
        this.password = password
        kept[PARTS] = ArrayList(parts.map { it.name })
        kept[HAS_PASSWORD] = password != null
    }

    /** Puts everything that was prepared into the [document]. */
    suspend fun saveTo(document: Uri): SavingResult {
        val names = kept.get<List<String>>(PARTS).orEmpty()
        val parts = BackupPart.entries.filterTo(mutableSetOf()) { it.name in names }
        val password = password
        this.password = null
        val isPasswordGone = kept.get<Boolean>(HAS_PASSWORD) == true && password == null
        val work = appScope.async {
            when {
                isPasswordGone -> {
                    // A backup that everybody can open would be a surprise.
                    documents.delete(document)
                    SavingResult.PasswordGone
                }
                save(document, parts, password) -> SavingResult.Saved
                else -> SavingResult.Failed
            }
        }
        return work.await()
    }

    private suspend fun save(document: Uri, parts: Set<BackupPart>, password: String?): Boolean {
        mutableState.update { it.copy(isSaving = true) }
        try {
            return documents.write(document, backups.create(parts), password)
        } finally {
            mutableState.update { it.copy(isSaving = false) }
        }
    }

    private companion object {
        const val PARTS = "parts"
        const val HAS_PASSWORD = "has password"
    }
}
