package app.brokoli5191.selkie.ui.command

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.backup.SavedCommands
import app.brokoli5191.selkie.backup.SealBackup
import app.brokoli5191.selkie.database.CommandDao
import app.brokoli5191.selkie.database.DatabaseWrites
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CommandsState(
    val templates: List<CommandTemplate>,
    /** Each of them once. */
    val shortcuts: List<OptionShortcut>,
)

/** How much was new in an export. */
data class Imported(val templates: Int, val shortcuts: Int)

class CommandsViewModel(
    private val commands: CommandDao,
    private val writes: DatabaseWrites = DatabaseWrites(),
) : ViewModel() {
    private val adding = Mutex()

    /** Null until everything has been read. */
    val state: StateFlow<CommandsState?> =
        combine(commands.templates(), commands.shortcuts()) { templates, shortcuts ->
                CommandsState(templates, shortcuts.distinctBy(OptionShortcut::option))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(template: CommandTemplate) {
        viewModelScope.launch { addNew(SavedCommands(listOf(template), shortcuts = emptyList())) }
    }

    fun delete(ids: Set<Int>) {
        viewModelScope.launch { writes.unlessFull { commands.deleteTemplates(ids.toList()) } }
    }

    fun add(shortcut: OptionShortcut) {
        val new = shortcut.copy(option = shortcut.option.trim())
        val exists = state.value?.shortcuts.orEmpty().any { it.option == new.option }
        if (new.option.isEmpty() || exists) return
        viewModelScope.launch { writes.unlessFull { commands.add(new) } }
    }

    fun remove(shortcut: OptionShortcut) {
        viewModelScope.launch {
            writes.unlessFull { commands.deleteShortcut(shortcut.option) }
        }
    }

    fun export(): String {
        val everything = state.value ?: return ""
        return SealBackup(everything.templates, everything.shortcuts).write()
    }

    fun export(ids: Set<Int>): String {
        val chosen = state.value?.templates.orEmpty().filter { it.id in ids }
        return SealBackup(chosen, shortcuts = emptyList()).write()
    }

    /**
     * Adds everything that is not there yet.
     *
     * @return null if there are no templates and no shortcuts in [text]
     */
    suspend fun import(text: String): Imported? {
        val backup = withContext(Dispatchers.Default) { SealBackup.read(text) }
        return backup?.commands?.let { addNew(it) }
    }

    /** Nobody wants the half of it, and tapping twice shall not add everything twice. */
    private suspend fun addNew(more: SavedCommands): Imported =
        withContext(NonCancellable) {
            adding.withLock {
                val templates = more.newTemplates(commands.templates().first())
                val shortcuts = more.newShortcuts(commands.shortcuts().first())
                writes.unlessFull {
                    templates.forEach { commands.save(it) }
                    shortcuts.forEach { commands.add(it) }
                    Imported(templates.size, shortcuts.size)
                } ?: Imported(0, 0)
            }
        }
}
