package app.brokoli5191.selkie.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.BackupSummary
import app.brokoli5191.selkie.backup.withoutLogin
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.ButtonPair
import app.brokoli5191.selkie.ui.component.CheckRow
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.PasswordInput
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.goToEnd
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.LocalMotion
import kotlinx.coroutines.launch

interface BackupActions {
    fun back()

    /** Asks for a file to restore. */
    fun restore()

    /**
     * Asks where to save a new backup.
     *
     * @param password null if everybody may open it
     */
    fun save(parts: Set<BackupPart>, password: String?)
}

/** What can be wrong with a new password. */
internal enum class PasswordProblem {
    TooShort,
    Different;

    companion object {
        fun of(password: CharSequence, repeated: CharSequence): PasswordProblem? =
            when {
                password.length < MIN_LENGTH -> TooShort
                !password.contentEquals(repeated) -> Different
                else -> null
            }

        const val MIN_LENGTH = 8
    }
}

/** A password that somebody makes up. It is only in memory as long as the page is open. */
private class NewPassword {
    val first = TextFieldState()
    val second = TextFieldState()

    val problem: PasswordProblem?
        get() = PasswordProblem.of(first.text, second.text)
}

/** Puts everything that Selkie knows into a file, or gets it out of one. */
@Composable
fun BackupScreen(
    settings: Settings,
    state: BackupState,
    actions: BackupActions,
    snackbars: SnackbarHostState,
) {
    // Logins only get into the file if somebody wants that.
    var leftOut by rememberSaveable { mutableStateOf(listOf(BackupPart.Logins)) }
    var wantsPassword by rememberSaveable { mutableStateOf(false) }
    val password = remember { NewPassword() }
    var showsProblem by remember { mutableStateOf(false) }

    val chosen =
        BackupPart.entries.filterTo(mutableSetOf()) {
            it !in leftOut && state.summary?.lacks(it) == false
        }
    val needsPassword = BackupPart.Logins in chosen
    val isLocked = wantsPassword || needsPassword
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
    val canSave = !state.isSaving && chosen.isNotEmpty()
    fun save() {
        // The keyboard has a button for that as well.
        if (!canSave) return
        if (isLocked && password.problem != null) {
            showsProblem = true
            scope.launch {
                list.goToEnd(motion)
                focus.requestFocus()
            }
        } else {
            actions.save(chosen, password.first.text.toString().takeIf { isLocked })
        }
    }
    Screen(
        title = stringResource(R.string.backup_title),
        subtitle = stringResource(R.string.backup_about),
        onBack = actions::back,
        dock = {
            ButtonPair(
                quiet =
                    PairedAction(stringResource(R.string.restore_do), onClick = actions::restore),
                strong =
                    PairedAction(
                        text =
                            stringResource(
                                if (state.isSaving) R.string.backup_saving
                                else R.string.backup_save,
                            ),
                        icon = R.drawable.ic_archive,
                        isEnabled = canSave,
                        onClick = ::save,
                    ),
                isMain = true,
                isInCard = false,
            )
        },
        snackbars = snackbars,
        listState = list,
    ) {
        val summary = state.summary ?: return@Screen
        heading(R.string.backup_parts)
        group {
            rows(BackupPart.entries, key = { it.name }) { part ->
                CheckRow(
                    title = stringResource(part.title),
                    checked = part in chosen,
                    onCheckedChange = { leftOut = if (it) leftOut - part else leftOut + part },
                    text = partText(part, summary, settings, isLocked),
                    icon = part.icon,
                    tint = part.tint,
                    enabled = !summary.lacks(part),
                )
            }
        }
        group {
            row(key = "protection") {
                val title = stringResource(R.string.backup_protect)
                if (needsPassword) {
                    // There is nothing to decide any more, but something to read.
                    TextRow(
                        title = title,
                        text = stringResource(R.string.backup_protect_logins),
                        icon = R.drawable.ic_lock,
                    )
                } else {
                    SwitchRow(
                        title = title,
                        checked = wantsPassword,
                        onCheckedChange = { wantsPassword = it },
                        text = stringResource(R.string.backup_protect_desc),
                        icon = R.drawable.ic_lock,
                    )
                }
            }
            if (isLocked) {
                row(key = "password") {
                    PasswordRow(
                        password,
                        problem = password.problem.takeIf { showsProblem },
                        focus = focus,
                        onDone = ::save,
                    )
                }
            }
        }
        item(key = "seal") {
            Text(
                text = stringResource(R.string.backup_from_seal),
                modifier = animatedItem().padding(horizontal = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** What there is to know before somebody puts a [part] into the backup. */
@Composable
private fun partText(
    part: BackupPart,
    summary: BackupSummary,
    settings: Settings,
    isLocked: Boolean,
): String? {
    val proxy = settings[Connection.Proxy]
    val hasProxyLogin = proxy != proxy.withoutLogin()
    return when {
        summary.lacks(part) -> stringResource(R.string.backup_nothing)
        part == BackupPart.Settings && hasProxyLogin && !isLocked ->
            stringResource(R.string.backup_without_proxy_login)
        part == BackupPart.Commands && summary.hasLoginInCommands && !isLocked ->
            stringResource(R.string.backup_open_commands, summary.commandsText())
        part == BackupPart.Logins ->
            pluralStringResource(R.plurals.backup_open_logins, summary.websites, summary.websites)
        else -> summary.text(part)
    }
}

@Composable
private fun RowPlace.PasswordRow(
    password: NewPassword,
    problem: PasswordProblem?,
    focus: FocusRequester,
    onDone: () -> Unit,
) {
    var isVisible by remember { mutableStateOf(false) }
    PlainRow(padding = PaddingValues(CardGap)) {
        Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
            PasswordInput(
                state = password.first,
                label = stringResource(R.string.password),
                modifier = Modifier.focusRequester(focus),
                isNew = true,
                isVisible = isVisible,
                onVisibleChange = { isVisible = it },
                problem =
                    if (problem == PasswordProblem.TooShort) {
                        stringResource(R.string.password_too_short, PasswordProblem.MIN_LENGTH)
                    } else {
                        null
                    },
                imeAction = ImeAction.Next,
            )
            PasswordInput(
                state = password.second,
                label = stringResource(R.string.password_again),
                isNew = true,
                isVisible = isVisible,
                problem =
                    if (problem == PasswordProblem.Different) {
                        stringResource(R.string.password_different)
                    } else {
                        null
                    },
                onKeyboardAction = { onDone() },
            )
        }
    }
}
