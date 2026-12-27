package app.brokoli5191.selkie.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.settings.DownloadSettings
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.storage.FolderAccess
import kotlinx.coroutines.flow.Flow

/** Keeps the choice of folders while the page is turned. */
class FoldersViewModel(
    settings: Settings,
    downloadSettings: DownloadSettings,
    access: FolderAccess,
    history: Flow<List<HistoryEntry>>,
) : ViewModel() {
    val folders = FolderChoices(settings, downloadSettings, access, history, viewModelScope)
}
