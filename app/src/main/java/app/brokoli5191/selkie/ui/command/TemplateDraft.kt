package app.brokoli5191.selkie.ui.command

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.CommandText
import app.brokoli5191.selkie.download.tidied

/**
 * What somebody is writing.
 *
 * @param saved the template as it was before
 * @param isChecked whether problems are shown, which nobody wants before the first line is written
 */
@Stable
class TemplateDraft(
    private val saved: CommandTemplate,
    val name: TextFieldState,
    val command: TextFieldState,
    isChecked: MutableState<Boolean> = mutableStateOf(false),
) {
    private var isChecked by isChecked

    val isNew: Boolean
        get() = saved.id == 0

    val isChanged: Boolean
        get() =
            name.text.trim().toString() != saved.name.trim() ||
                command.text.trim().toString() != saved.template.trim()

    val isNameMissing: Boolean
        get() = isChecked && name.text.isBlank()

    val commandProblem: CommandProblem?
        get() = if (isChecked) problemOf(command.text.toString()) else null

    /** @return whether it can be saved, otherwise the problems are shown from now on */
    fun check(): Boolean {
        isChecked = true
        return !isNameMissing && commandProblem == null
    }
}

/** Survives everything that can happen to the app in the meantime. */
@Composable
fun rememberTemplateDraft(saved: CommandTemplate): TemplateDraft {
    val name = rememberTextFieldState(saved.name)
    val command = rememberTextFieldState(saved.template)
    val isChecked = rememberSaveable { mutableStateOf(false) }
    return remember(saved, name, command, isChecked) {
        TemplateDraft(saved, name, command, isChecked)
    }
}

sealed interface CommandProblem {
    data object Missing : CommandProblem

    /** @param text the line from the quote on */
    data class OpenQuote(val text: String) : CommandProblem
}

/** Why yt-dlp could not do anything with a command, or null if it can. */
internal fun problemOf(command: String): CommandProblem? {
    if (command.tidied().isEmpty()) return CommandProblem.Missing
    val quote = CommandText(command).openQuote ?: return null
    val line = command.substring(quote).lineSequence().first()
    return CommandProblem.OpenQuote(
        if (line.length > MAX_QUOTE) line.take(MAX_QUOTE).trimEnd() + "…" else line,
    )
}

private const val MAX_QUOTE = 24
