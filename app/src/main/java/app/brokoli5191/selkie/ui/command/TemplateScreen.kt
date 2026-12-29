package app.brokoli5191.selkie.ui.command

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.Covered
import app.brokoli5191.selkie.ui.component.FilterChips
import app.brokoli5191.selkie.ui.component.HiddenEnds
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.ScreenFrame
import app.brokoli5191.selkie.ui.component.TextInput
import app.brokoli5191.selkie.ui.component.contentMargin
import app.brokoli5191.selkie.ui.component.roundEnds
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.code
import app.brokoli5191.selkie.ui.theme.codeBlock
import app.brokoli5191.selkie.ui.theme.screen

interface TemplateActions {
    /** Asks first if something would be lost. */
    fun back()

    fun save()

    /** Asks before it does something. */
    fun delete()

    fun paste()

    fun openDocumentation()
}

/** Where a template is written. */
@Composable
fun TemplateScreen(
    draft: TemplateDraft,
    shortcuts: List<String>,
    actions: TemplateActions,
    snackbars: SnackbarHostState,
) {
    val nameFocus = remember { FocusRequester() }
    val commandFocus = remember { FocusRequester() }
    ScreenFrame(
        title = stringResource(if (draft.isNew) R.string.new_template else R.string.template),
        onBack = actions::back,
        actions = {
            if (!draft.isNew) {
                IconAction(
                    icon = R.drawable.ic_delete,
                    label = stringResource(R.string.delete),
                    onClick = actions::delete,
                )
            }
        },
        mainAction = {
            MainButton(
                text = stringResource(R.string.save),
                onClick = {
                    when {
                        draft.check() -> actions.save()
                        // It may be out of view by now.
                        draft.isNameMissing -> nameFocus.requestFocus()
                        else -> commandFocus.requestFocus()
                    }
                },
                icon = R.drawable.ic_check,
            )
        },
        snackbars = snackbars,
    ) { padding ->
        val direction = LocalLayoutDirection.current
        val margin = contentMargin()
        val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        // The page ends at the keyboard, but it goes on behind the navigation bar.
        val covered = padding.calculateBottomPadding() - keyboard + 24.dp
        WritingArea(
            covered = covered,
            margin = margin,
            modifier =
                Modifier.padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                    bottom = keyboard,
                ),
        ) {
            Column(Modifier.padding(start = margin, top = 8.dp, end = margin, bottom = covered)) {
                TextInput(
                    state = draft.name,
                    modifier = Modifier.focusRequester(nameFocus),
                    label = stringResource(R.string.command_name),
                    problem =
                        if (draft.isNameMissing) stringResource(R.string.command_name_missing)
                        else null,
                    container = MaterialTheme.colorScheme.card,
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                )
                TextInput(
                    state = draft.command,
                    modifier = Modifier.padding(top = 12.dp).focusRequester(commandFocus),
                    label = stringResource(R.string.command),
                    hint = stringResource(R.string.command_hint),
                    problem = draft.commandProblem?.text(),
                    textStyle = MaterialTheme.typography.bodyLarge.codeBlock(),
                    container = MaterialTheme.colorScheme.card,
                    // The keyboard shall not correct what it takes for a mistake.
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6),
                )
                FilterChips(Modifier.padding(top = 8.dp)) {
                    InsertChip(
                        text = stringResource(R.string.paste),
                        onClick = actions::paste,
                        icon = R.drawable.ic_content_paste,
                    )
                    shortcuts.forEach { option ->
                        InsertChip(
                            text = option,
                            onClick = { draft.command.insertOption(option) },
                            style = MaterialTheme.typography.labelLarge.code(),
                        )
                    }
                }
                Column(Modifier.padding(top = 16.dp)) {
                    RowPlace(SelkieShapes.row(0, 1), MaterialTheme.colorScheme.card)
                        .DocumentationRow(actions::openDocumentation)
                }
            }
        }
    }
}

@Composable
private fun CommandProblem.text(): String =
    when (this) {
        CommandProblem.Missing -> stringResource(R.string.command_missing)
        is CommandProblem.OpenQuote -> stringResource(R.string.command_open_quote, text)
    }

/** Writes something into the command. */
@Composable
private fun InsertChip(
    text: String,
    onClick: () -> Unit,
    @DrawableRes icon: Int? = null,
    style: TextStyle = MaterialTheme.typography.labelLarge,
) {
    val interactions = remember { MutableInteractionSource() }
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text = text,
                modifier = Modifier.widthIn(max = 240.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = style,
            )
        },
        leadingIcon =
            icon?.let {
                { LivelyIcon(it, interactions, Modifier.size(AssistChipDefaults.IconSize)) }
            },
        shape = SelkieShapes.Pill,
        colors =
            AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.card,
                labelColor = MaterialTheme.colorScheme.onSurface,
                leadingIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        border = null,
        interactionSource = interactions,
    )
}

/**
 * Scrolls, and keeps the line that somebody writes in out from under the main action.
 *
 * @param covered how much of the end lies behind the main action and what is below it
 * @param margin beside everything in it
 */
@Composable
private fun WritingArea(
    covered: Dp,
    margin: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    val ends = HiddenEnds(above = { scroll.value }, below = { 0 })
    val page = MaterialTheme.colorScheme.screen
    Covered(bottom = covered) { uncovered ->
        Box(
            modifier
                .fillMaxSize()
                .roundEnds(ends, page, PaddingValues(horizontal = margin))
                .verticalScroll(scroll),
        ) {
            uncovered.Content(content)
        }
    }
}
