package app.brokoli5191.selkie.ui.command

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.OptionShortcut
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.BackAction
import app.brokoli5191.selkie.ui.component.CheckCircle
import app.brokoli5191.selkie.ui.component.EndSelectionAction
import app.brokoli5191.selkie.ui.component.Exchange
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.LeavesSelkie
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.PickerRow
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.QuietButton
import app.brokoli5191.selkie.ui.component.RowGroupScope
import app.brokoli5191.selkie.ui.component.RowPadding
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SelectionToolbar
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.TextDialog
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.component.rememberCopyMark
import app.brokoli5191.selkie.ui.component.rowColors
import app.brokoli5191.selkie.ui.sheet.chosen
import app.brokoli5191.selkie.ui.theme.code

interface CommandsActions {
    /** Ends the selection first if there is one. */
    fun back()

    fun openDocumentation()

    fun writeTemplate()

    fun edit(template: CommandTemplate)

    fun add(template: CommandTemplate)

    fun select(ids: Set<Int>)

    /** Asks before it does something. */
    fun delete(ids: Set<Int>)

    fun export(ids: Set<Int>)

    fun exportAll()

    fun import()

    fun add(shortcut: OptionShortcut)

    fun remove(shortcut: OptionShortcut)
}

/**
 * Whether commands are offered at all, and the templates for them.
 *
 * @param state null while it is being read
 * @param selected the IDs of the templates that the actions in the bar are for
 */
@Composable
fun CommandsScreen(
    settings: Settings,
    state: CommandsState?,
    selected: Set<Int>,
    actions: CommandsActions,
    snackbars: SnackbarHostState,
) {
    val shown = state.takeIf { settings[Behavior.Commands] }
    val templates = shown?.templates.orEmpty()
    var isAddingShortcut by rememberSaveable { mutableStateOf(false) }
    val isSelecting = selected.isNotEmpty()
    val templatesTitle = stringResource(R.string.command_templates)
    val shortcutsTitle = stringResource(R.string.shortcuts)
    Screen(
        title =
            if (isSelecting) stringResource(R.string.selected_item_count, selected.size)
            else stringResource(R.string.commands),
        onBack = actions::back,
        actions = {
            Exchange(isSelecting) {
                if (it) {
                    IconAction(
                        icon = R.drawable.ic_select_all,
                        label = stringResource(R.string.select_all),
                        onClick = { actions.select(templates.ids()) },
                        enabled = selected.size < templates.size,
                    )
                }
            }
        },
        mainAction =
            if (shown == null) null
            else {
                { MainActionOrSelection(selected, actions) }
            },
        snackbars = snackbars,
        navigation = {
            Exchange(isSelecting) {
                if (it) EndSelectionAction(actions::back) else BackAction(actions::back)
            }
        },
        mainActionPosition = if (isSelecting) FabPosition.Center else FabPosition.End,
    ) {
        group {
            offer(settings, templates)
            row("documentation") { DocumentationRow(actions::openDocumentation) }
        }
        if (shown == null) return@Screen
        heading(templatesTitle, key = "templates")
        group {
            if (templates.isEmpty()) {
                row("empty") {
                    TextRow(
                        title = stringResource(R.string.command_empty),
                        text = stringResource(R.string.command_empty_desc),
                    )
                }
                row("example") { ExampleRow(onUse = actions::add) }
            } else {
                rows(templates, key = CommandTemplate::id) { template ->
                    TemplateRow(template, selected, actions)
                }
            }
        }
        if (templates.isNotEmpty() || shown.shortcuts.isNotEmpty()) {
            heading(shortcutsTitle, key = "shortcuts")
            group {
                rows(shown.shortcuts, key = { "shortcut ${it.option}" }) {
                    ShortcutRow(it, actions)
                }
                row("add shortcut") {
                    ActionRow(
                        title = stringResource(R.string.command_add_shortcut),
                        onClick = { isAddingShortcut = true },
                        text =
                            if (shown.shortcuts.isNotEmpty()) null
                            else stringResource(R.string.command_add_shortcut_desc),
                        icon = R.drawable.ic_add,
                    )
                }
            }
        }
        group { transfer(hasTemplates = templates.isNotEmpty(), actions) }
    }
    if (isAddingShortcut) {
        ShortcutDialog(
            existing = state?.shortcuts.orEmpty(),
            onConfirm = { actions.add(OptionShortcut(option = it)) },
            onDismiss = { isAddingShortcut = false },
        )
    }
}

private fun List<CommandTemplate>.ids(): Set<Int> = mapTo(mutableSetOf(), CommandTemplate::id)

@Composable
private fun MainActionOrSelection(selected: Set<Int>, actions: CommandsActions) {
    if (selected.isEmpty()) {
        MainButton(
            text = stringResource(R.string.new_template),
            onClick = actions::writeTemplate,
            icon = R.drawable.ic_add,
        )
    } else {
        SelectionToolbar(selected.size) {
            IconAction(
                icon = R.drawable.ic_content_copy,
                label = stringResource(R.string.export_to_clipboard),
                onClick = { actions.export(selected) },
            )
            IconAction(
                icon = R.drawable.ic_delete,
                label = stringResource(R.string.delete),
                onClick = { actions.delete(selected) },
            )
        }
    }
}

private fun RowGroupScope.offer(settings: Settings, templates: List<CommandTemplate>) {
    row("offer") {
        SwitchRow(
            title = stringResource(R.string.command_offer),
            icon = R.drawable.ic_terminal,
            checked = settings[Behavior.Commands],
            onCheckedChange = { settings[Behavior.Commands] = it },
            text = stringResource(R.string.command_offer_desc),
        )
    }
    val first = templates.chosen(settings)
    // With only one of them there is nothing to choose.
    if (first != null && templates.size > 1) {
        row("first") {
            PickerRow(
                title = stringResource(R.string.command_suggested),
                icon = R.drawable.ic_play_arrow,
                options = templates,
                selected = first,
                onSelect = { settings[Behavior.Template] = it.id },
                label = { it.name },
            )
        }
    }
}

/** Leads to the list of everything that can stand in a command. */
@Composable
internal fun RowPlace.DocumentationRow(onClick: () -> Unit) {
    ActionRow(
        title = stringResource(R.string.command_all_options),
        icon = R.drawable.ic_article,
        onClick = onClick,
        trailing = { LeavesSelkie() },
    )
}

/** Something that the app cannot do without a command. */
@Composable
private fun RowPlace.ExampleRow(onUse: (CommandTemplate) -> Unit) {
    val example =
        CommandTemplate(
            id = 0,
            name = stringResource(R.string.command_example_name),
            template = "--extract-audio --audio-format wav",
        )
    PlainRow {
        Column {
            Text(
                text = stringResource(R.string.command_example),
                modifier = Modifier.padding(bottom = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(example.name)
            Text(
                text = example.template,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.code(),
            )
            QuietButton(
                text = stringResource(R.string.command_use_example),
                onClick = { onUse(example) },
                modifier = Modifier.padding(top = 12.dp),
                icon = R.drawable.ic_add,
            )
        }
    }
}

/** A tap edits it. As soon as one is selected, a tap selects the others as well. */
@Composable
private fun RowPlace.TemplateRow(
    template: CommandTemplate,
    selected: Set<Int>,
    actions: CommandsActions,
) {
    val options: @Composable () -> Unit = {
        Text(
            text = template.template.firstLine,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium.code(),
        )
    }
    if (selected.isEmpty()) {
        SegmentedListItem(
            onClick = { actions.edit(template) },
            shapes = shapes,
            supportingContent = options,
            verticalAlignment = Alignment.CenterVertically,
            onLongClick = { actions.select(setOf(template.id)) },
            onLongClickLabel = stringResource(R.string.select),
            colors = rowColors(color),
            contentPadding = RowPadding,
        ) {
            Text(template.name)
        }
        return
    }
    val haptics = LocalHapticFeedback.current
    val isSelected = template.id in selected
    SegmentedListItem(
        checked = isSelected,
        onCheckedChange = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            actions.select(if (it) selected + template.id else selected - template.id)
        },
        shapes = shapes,
        trailingContent = { CheckCircle(isSelected) },
        supportingContent = options,
        verticalAlignment = Alignment.CenterVertically,
        colors = rowColors(color),
        contentPadding = RowPadding,
    ) {
        Text(template.name)
    }
}

@Composable
private fun RowPlace.ShortcutRow(shortcut: OptionShortcut, actions: CommandsActions) {
    SegmentedListItem(
        shapes = shapes,
        trailingContent = {
            IconAction(
                icon = R.drawable.ic_close,
                label = stringResource(R.string.command_remove_shortcut, shortcut.option),
                onClick = { actions.remove(shortcut) },
            )
        },
        verticalAlignment = Alignment.CenterVertically,
        colors = rowColors(color),
        // The icon brings its own free space.
        contentPadding = PaddingValues(start = 20.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
    ) {
        Text(shortcut.option, style = MaterialTheme.typography.bodyMedium.code())
    }
}

private fun RowGroupScope.transfer(hasTemplates: Boolean, actions: CommandsActions) {
    row("import") {
        ActionRow(
            title = stringResource(R.string.import_from_clipboard),
            onClick = actions::import,
            text = stringResource(R.string.command_import_desc),
            icon = R.drawable.ic_content_paste,
        )
    }
    if (hasTemplates) {
        row("export") {
            val mark = rememberCopyMark()
            ActionRow(
                title = stringResource(R.string.export_to_clipboard),
                onClick = {
                    actions.exportAll()
                    mark.copied()
                },
                icon = mark.icon,
            )
        }
    }
}

@Composable
private fun ShortcutDialog(
    existing: List<OptionShortcut>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    TextDialog(
        title = stringResource(R.string.command_add_shortcut),
        value = "",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        hint = stringResource(R.string.command_add_shortcut_desc),
        placeholder = "--no-mtime",
        // The keyboard shall not correct what it takes for a mistake.
        keyboardType = KeyboardType.Uri,
        canBeEmpty = false,
        problemOf = { text ->
            if (existing.none { it.option == text.trim() }) null
            else stringResource(R.string.command_shortcut_exists)
        },
    )
}
