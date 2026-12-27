package app.brokoli5191.selkie.database

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeCommandDao(vararg templates: CommandTemplate) : CommandDao {
    private val templates = MutableStateFlow(templates.asList())
    private val shortcuts = MutableStateFlow(emptyList<OptionShortcut>())

    override fun templates(): Flow<List<CommandTemplate>> = templates

    override suspend fun template(id: Int): CommandTemplate? = templates.value.find { it.id == id }

    override suspend fun save(template: CommandTemplate): Long {
        val isNew = templates.value.none { it.id == template.id }
        templates.update { all -> all.filter { it.id != template.id } + template }
        return if (isNew) template.id.toLong() else -1
    }

    override suspend fun deleteTemplates(ids: List<Int>) = templates.update { all ->
        all.filter { it.id !in ids }
    }

    override fun shortcuts(): Flow<List<OptionShortcut>> = shortcuts

    override suspend fun add(shortcut: OptionShortcut) = shortcuts.update { it + shortcut }

    override suspend fun deleteShortcut(option: String) = shortcuts.update { all ->
        all.filter { it.option != option }
    }
}
