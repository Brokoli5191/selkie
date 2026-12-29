package app.brokoli5191.selkie.ui.backup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.backup.BackupContent
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.LooseEnds
import app.brokoli5191.selkie.backup.RestoreMode
import app.brokoli5191.selkie.backup.canBeAdded
import app.brokoli5191.selkie.cookies.hostOf
import app.brokoli5191.selkie.cookies.websiteOf
import app.brokoli5191.selkie.storage.FolderProblem
import app.brokoli5191.selkie.storage.FolderUse
import app.brokoli5191.selkie.storage.SdCardProblem
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ChoiceRow
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.PasswordInput
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.settings.explanation
import app.brokoli5191.selkie.ui.settings.icon
import app.brokoli5191.selkie.ui.settings.label
import app.brokoli5191.selkie.ui.text.momentText
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.RowGap

interface RestoreActions {
    fun back()

    /** Asks for another file. */
    fun chooseFile()

    fun open(password: String)

    fun choose(mode: RestoreMode)

    fun chooseFolder(use: FolderUse)

    fun chooseOnSdCard()

    fun restore()

    fun signIn(address: String)

    fun openNetwork()

    /** Leads to where the downloads are. */
    fun finish()
}

/** A folder in a backup in which nothing can be saved on this phone. */
data class BrokenFolder(
    val use: FolderUse,
    /** For example "Movies/Clips". */
    val name: String,
    val problem: FolderProblem,
)

/**
 * Gets everything out of a backup that is in it.
 *
 * @param brokenFolders those to which files would go
 */
@Composable
fun RestoreScreen(
    state: RestoreState,
    brokenFolders: List<BrokenFolder>,
    sdCardProblem: SdCardProblem?,
    actions: RestoreActions,
    snackbars: SnackbarHostState,
) {
    // It is only in memory as long as the page is open.
    val password = remember { TextFieldState() }
    fun unlock() = actions.open(password.text.toString())
    Screen(
        title = stringResource(R.string.restore_title),
        subtitle = subtitleOf(state),
        onBack = actions::back,
        dock = dockOf(state, actions, canUnlock = password.text.isNotEmpty(), ::unlock),
        snackbars = snackbars,
    ) {
        when (state) {
            RestoreState.Reading ->
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), Alignment.Center) {
                        Loading()
                    }
                }
            is RestoreState.Locked ->
                group { row { PasswordRow(password, state, onDone = ::unlock) } }
            is RestoreState.Unusable ->
                item {
                    EmptyState(
                        icon = R.drawable.ic_error,
                        title = stringResource(state.problem.title),
                        text = stringResource(state.problem.explanation),
                    )
                }
            is RestoreState.Ready -> {
                notices(state)
                modes(state, actions)
                if (state.mode == RestoreMode.Replace) {
                    folders(brokenFolders, sdCardProblem, actions)
                }
                heading(R.string.backup_parts)
                group { rows(state.parts.toList(), key = { it.name }) { PartRow(it, state) } }
            }
            is RestoreState.Done -> done(state, actions)
        }
    }
}

@Composable
private fun subtitleOf(state: RestoreState): String? =
    when (state) {
        is RestoreState.Ready ->
            if (state.createdAt == 0L) null
            else stringResource(R.string.restore_created, momentText(state.createdAt))
        else -> null
    }

/** What there is to do now, or null if there is nothing but to wait. */
private fun dockOf(
    state: RestoreState,
    actions: RestoreActions,
    canUnlock: Boolean,
    unlock: () -> Unit,
): (@Composable () -> Unit)? =
    when (state) {
        RestoreState.Reading -> null
        is RestoreState.Locked -> ({
                MainButton(
                    text =
                        stringResource(
                            if (state.isOpening) R.string.restore_unlocking
                            else R.string.restore_unlock,
                        ),
                    onClick = unlock,
                    icon = R.drawable.ic_lock,
                    enabled = canUnlock,
                    isWide = true,
                    isBusy = state.isOpening,
                )
            })
        is RestoreState.Unusable -> ({
                MainButton(
                    text = stringResource(R.string.restore_other_file),
                    onClick = actions::chooseFile,
                    icon = R.drawable.ic_folder,
                    isWide = true,
                )
            })
        is RestoreState.Ready -> ({ RestoreButton(state, actions::restore) })
        is RestoreState.Done -> ({
                MainButton(
                    text = stringResource(R.string.restore_finish),
                    onClick = actions::finish,
                    icon = R.drawable.ic_download,
                    isWide = true,
                )
            })
    }

@Composable
private fun RestoreButton(state: RestoreState.Ready, onClick: () -> Unit) {
    val hasNoChoice = state.modes.size == 1
    MainButton(
        text =
            stringResource(
                when {
                    state.isRestoring -> R.string.restore_running
                    hasNoChoice -> R.string.restore_do
                    state.mode == RestoreMode.Add -> R.string.restore_add
                    else -> R.string.restore_replace
                },
            ),
        onClick = onClick,
        icon =
            when {
                hasNoChoice -> R.drawable.ic_settings_backup_restore
                state.mode == RestoreMode.Add -> R.drawable.ic_add
                else -> R.drawable.ic_swap_horiz
            },
        isWide = true,
        isBusy = state.isRestoring,
    )
}

@Composable
private fun RowPlace.PasswordRow(
    password: TextFieldState,
    state: RestoreState.Locked,
    onDone: () -> Unit,
) {
    var isVisible by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    PlainRow(padding = PaddingValues(CardGap)) {
        PasswordInput(
            state = password,
            label = stringResource(R.string.password),
            modifier = Modifier.focusRequester(focus),
            isVisible = isVisible,
            onVisibleChange = { isVisible = it },
            problem = if (state.isWrong) stringResource(R.string.restore_wrong_password) else null,
            enabled = !state.isOpening,
            onKeyboardAction = { if (password.text.isNotEmpty()) onDone() },
        )
    }
    LaunchedEffect(state.isWrong) { focus.requestFocus() }
}

private fun LazyListScope.notices(state: RestoreState.Ready) {
    if (state.hasFailed) {
        item(key = "failed") {
            Notice(
                text = stringResource(R.string.restore_failed_desc),
                icon = R.drawable.ic_error,
                modifier = animatedItem().padding(bottom = 20.dp),
                title = stringResource(R.string.restore_failed),
                kind = NoticeKind.Problem,
            )
        }
    }
    // Otherwise the choice says that.
    if (state.replacesSomething && state.modes.size == 1) {
        item(key = "replaces") {
            Notice(
                text = stringResource(R.string.restore_replace_desc),
                icon = R.drawable.ic_info,
                modifier = animatedItem().padding(bottom = 20.dp),
            )
        }
    }
}

private fun LazyListScope.modes(state: RestoreState.Ready, actions: RestoreActions) {
    if (state.modes.size == 1) return
    group {
        rows(state.modes, key = { it.name }) { mode ->
            ChoiceRow(
                title = stringResource(mode.label),
                selected = mode == state.mode,
                onClick = { actions.choose(mode) },
                text = stringResource(mode.explanation),
                enabled = !state.isRestoring,
            )
        }
    }
}

private fun LazyListScope.folders(
    broken: List<BrokenFolder>,
    sdCardProblem: SdCardProblem?,
    actions: RestoreActions,
) {
    if (broken.isEmpty() && sdCardProblem == null) return
    item(key = "folders") {
        Notice(
            text = stringResource(R.string.restore_folders_desc),
            icon = R.drawable.ic_folder,
            modifier = animatedItem().padding(bottom = RowGap),
            title = stringResource(R.string.restore_folders),
            kind = NoticeKind.Problem,
        )
    }
    group {
        if (sdCardProblem != null) {
            row(key = "sd card") {
                ActionRow(
                    title = stringResource(R.string.folder_sd_card),
                    onClick = actions::chooseOnSdCard,
                    text = stringResource(sdCardProblem.explanation),
                    icon = R.drawable.ic_sd_card,
                )
            }
        }
        rows(broken, key = { "folder ${it.use}" }) { folder ->
            ActionRow(
                title =
                    stringResource(
                        R.string.restore_folder,
                        stringResource(folder.use.label),
                        folder.name,
                    ),
                onClick = { actions.chooseFolder(folder.use) },
                text = stringResource(folder.problem.explanation(folder.use)),
                icon = folder.use.icon,
            )
        }
    }
}

@Composable
private fun RowPlace.PartRow(part: BackupPart, state: RestoreState.Ready) {
    val counts = state.mode == RestoreMode.Replace || part.canBeAdded
    TextRow(
        title = stringResource(part.title),
        text = if (counts) state.summary.text(part) else stringResource(R.string.restore_stays),
        icon = part.icon,
        tint = part.tint,
        enabled = counts,
    )
}

private fun LazyListScope.done(state: RestoreState.Done, actions: RestoreActions) {
    item {
        EmptyState(
            icon = R.drawable.ic_check,
            isDone = true,
            title = stringResource(R.string.restore_done),
            text =
                if (state.looseEnds == LooseEnds()) null
                else stringResource(R.string.restore_done_almost),
        )
    }
    group {
        rows(state.looseEnds.websites, key = { it }) { address ->
            ActionRow(
                title = websiteOf(hostOf(address)),
                onClick = { actions.signIn(address) },
                text = stringResource(R.string.restore_sign_in),
                icon = R.drawable.ic_login,
            )
        }
        if (state.looseEnds.proxyLogin) {
            row(key = "proxy") {
                ActionRow(
                    title = stringResource(R.string.proxy),
                    onClick = actions::openNetwork,
                    text = stringResource(R.string.restore_proxy_login),
                    icon = R.drawable.ic_wifi,
                )
            }
        }
    }
}

@get:StringRes
private val RestoreMode.label: Int
    get() =
        when (this) {
            RestoreMode.Add -> R.string.restore_add
            RestoreMode.Replace -> R.string.restore_replace
        }

@get:StringRes
private val RestoreMode.explanation: Int
    get() =
        when (this) {
            RestoreMode.Add -> R.string.restore_add_desc
            RestoreMode.Replace -> R.string.restore_replace_desc
        }

@get:StringRes
private val BackupContent.Problem.title: Int
    get() =
        when (this) {
            BackupContent.Problem.Closed -> R.string.restore_closed
            BackupContent.Problem.NoBackup -> R.string.restore_no_backup
            BackupContent.Problem.Damaged -> R.string.restore_damaged
            BackupContent.Problem.TooNew -> R.string.restore_too_new
        }

@get:StringRes
private val BackupContent.Problem.explanation: Int
    get() =
        when (this) {
            BackupContent.Problem.Closed -> R.string.restore_closed_desc
            BackupContent.Problem.NoBackup -> R.string.restore_no_backup_desc
            BackupContent.Problem.Damaged -> R.string.restore_damaged_desc
            BackupContent.Problem.TooNew -> R.string.restore_too_new_desc
        }
