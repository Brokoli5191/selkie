package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ConfirmDialog
import app.brokoli5191.selkie.ui.component.LeavesSelkie
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.component.rememberCopyMark
import app.brokoli5191.selkie.ui.text.sizeText

interface TroubleshootingActions {
    fun back()

    fun openUpdates()

    fun openCookies()

    fun emptyCache()

    fun copyVersions()

    fun reportWebsite()

    fun reportApp()

    fun deleteUnfinished()
}

/** For when it does not work. What helps most often stands at the top. */
@Composable
fun TroubleshootingScreen(
    settings: Settings,
    leftovers: Leftovers,
    actions: TroubleshootingActions,
    snackbars: SnackbarHostState,
) {
    Screen(
        title = stringResource(R.string.trouble_shooting),
        onBack = actions::back,
        snackbars = snackbars,
    ) {
        heading(R.string.troubleshooting_first)
        group {
            row(key = "ytdlp update action") {
                ActionRow(
                    title = stringResource(R.string.ytdlp_update_action),
                    icon = R.drawable.ic_update,
                    text = stringResource(R.string.troubleshooting_update_desc),
                    onClick = actions::openUpdates,
                )
            }
            row(key = "troubleshooting sign in") {
                ActionRow(
                    title = stringResource(R.string.troubleshooting_sign_in),
                    icon = R.drawable.ic_login,
                    text = stringResource(R.string.troubleshooting_sign_in_desc),
                    onClick = actions::openCookies,
                )
            }
            row(key = "cache") { CacheRow(leftovers.cache, actions::emptyCache) }
        }
        heading(R.string.troubleshooting_then)
        group {
            row(key = Behavior.Verbose.key) {
                SwitchRow(
                    title = stringResource(R.string.troubleshooting_verbose),
                    icon = R.drawable.ic_article,
                    text = stringResource(R.string.troubleshooting_verbose_desc),
                    checked = settings[Behavior.Verbose],
                    onCheckedChange = { settings[Behavior.Verbose] = it },
                )
            }
            row(key = "troubleshooting versions") {
                val mark = rememberCopyMark()
                ActionRow(
                    title = stringResource(R.string.troubleshooting_versions),
                    icon = mark.icon,
                    text = stringResource(R.string.troubleshooting_versions_desc),
                    onClick = {
                        actions.copyVersions()
                        mark.copied()
                    },
                )
            }
            row(key = "troubleshooting report website") {
                ActionRow(
                    title = stringResource(R.string.troubleshooting_report_website),
                    icon = R.drawable.ic_public,
                    text = stringResource(R.string.troubleshooting_report_website_desc),
                    onClick = actions::reportWebsite,
                    trailing = { LeavesSelkie() },
                )
            }
            row(key = "troubleshooting report app") {
                ActionRow(
                    title = stringResource(R.string.troubleshooting_report_app),
                    icon = R.drawable.ic_bug_report,
                    text = stringResource(R.string.troubleshooting_report_app_desc),
                    onClick = actions::reportApp,
                    trailing = { LeavesSelkie() },
                )
            }
        }
        heading(R.string.troubleshooting_space)
        group {
            row(key = "unfinished files") {
                UnfinishedFilesRow(leftovers, actions::deleteUnfinished)
            }
        }
    }
}

/** @param size in bytes, or null while nobody knows */
@Composable
private fun RowPlace.CacheRow(size: Long?, onEmpty: () -> Unit) {
    ActionRow(
        title = stringResource(R.string.troubleshooting_cache),
        icon = R.drawable.ic_cleaning_services,
        text =
            when (size) {
                null -> null
                0L -> stringResource(R.string.troubleshooting_cache_empty)
                else -> stringResource(R.string.troubleshooting_cache_desc, sizeText(size))
            },
        onClick = onEmpty,
        enabled = size != null && size > 0,
    )
}

@Composable
private fun RowPlace.UnfinishedFilesRow(leftovers: Leftovers, onDelete: () -> Unit) {
    val (_, size, recordings) = leftovers
    var isAsking by rememberSaveable { mutableStateOf(false) }
    ActionRow(
        title = stringResource(R.string.unfinished_files),
        icon = R.drawable.ic_delete,
        text =
            when {
                size == null -> null
                size > 0 -> stringResource(R.string.unfinished_files_stopped, sizeText(size))
                recordings > 0 ->
                    stringResource(R.string.unfinished_files_recordings, sizeText(recordings))

                else -> stringResource(R.string.unfinished_files_none)
            },
        onClick = { isAsking = true },
        enabled = size != null && size > 0,
    )
    if (isAsking && size != null) {
        ConfirmDialog(
            title = stringResource(R.string.unfinished_files_question),
            text =
                stringResource(
                    if (recordings > 0) R.string.unfinished_files_all_but_recordings
                    else R.string.unfinished_files_begin_anew,
                    sizeText(size),
                ),
            action = stringResource(R.string.delete),
            onConfirm = onDelete,
            onDismiss = { isAsking = false },
            isDestructive = true,
        )
    }
}
