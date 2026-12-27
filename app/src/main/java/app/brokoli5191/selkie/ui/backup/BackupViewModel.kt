package app.brokoli5191.selkie.ui.backup

import android.net.Uri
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

/** @param appScope for work that has to be finished even if the user is gone already */
class BackupViewModel(
    private val appScope: CoroutineScope,
    private val backups: Backups,
    private val documents: BackupDocuments,
) : ViewModel() {
    private val mutableState = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = mutableState.asStateFlow()

    /** What to save as soon as there is a place for it. */
    private var order: Order? = null

    private class Order(val parts: Set<BackupPart>, val password: String?)

    /** Something may have been downloaded in the meantime. */
    fun count() {
        viewModelScope.launch {
            val summary = backups.create(BackupPart.entries.toSet()).summary()
            mutableState.update { it.copy(summary = summary) }
        }
    }

    /** @param password null if everybody may open the backup */
    fun prepare(parts: Set<BackupPart>, password: String?) {
        order = Order(parts, password)
    }

    /** @return whether everything that was prepared is in the [document] */
    suspend fun saveTo(document: Uri): Boolean = appScope.async { save(document) }.await()

    private suspend fun save(document: Uri): Boolean {
        val order = order
        this.order = null
        if (order == null) {
            // Android has ended Selkie while the picker was open, and passwords are kept nowhere.
            documents.delete(document)
            return false
        }
        mutableState.update { it.copy(isSaving = true) }
        try {
            return documents.write(document, backups.create(order.parts), order.password)
        } finally {
            mutableState.update { it.copy(isSaving = false) }
        }
    }
}
