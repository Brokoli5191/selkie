package app.brokoli5191.selkie.ui.command

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.selkie.database.CommandDao
import app.brokoli5191.selkie.database.DatabaseWrites
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.download.tidied
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @param id 0 for a new template */
class TemplateViewModel(
    id: Int,
    private val commands: CommandDao,
    private val writes: DatabaseWrites = DatabaseWrites(),
) : ViewModel() {
    private val mutableSaved = MutableStateFlow(if (id == 0) NewTemplate else null)
    private val mutableIsDone = MutableStateFlow(false)
    private var change: Job? = null

    /** The template without the latest changes, null while it is being read. */
    val saved: StateFlow<CommandTemplate?> = mutableSaved.asStateFlow()

    val shortcuts: StateFlow<List<String>> =
        commands
            .shortcuts()
            .map { shortcuts -> shortcuts.map(OptionShortcut::option).distinct() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Whether the template is saved or deleted, so that there is nothing left to do here. */
    val isDone: StateFlow<Boolean> = mutableIsDone.asStateFlow()

    init {
        if (id != 0) {
            // What somebody writes is worth more than a template that is gone by now.
            viewModelScope.launch { mutableSaved.value = commands.template(id) ?: NewTemplate }
        }
    }

    fun save(name: String, command: String) = change {
        commands.save(it.copy(name = name.trim(), template = command.tidied()))
    }

    fun delete() = change { commands.deleteTemplates(listOf(it.id)) }

    /** Only once, otherwise a second tap would save a new template twice. */
    private fun change(action: suspend (CommandTemplate) -> Unit) {
        val template = saved.value ?: return
        if (change != null) return
        change = viewModelScope.launch {
            if (writes.unlessFull { action(template) } != null) mutableIsDone.value = true
            // Somebody can make space and then save it.
            else change = null
        }
    }

    private companion object {
        val NewTemplate = CommandTemplate(id = 0, name = "", template = "")
    }
}
