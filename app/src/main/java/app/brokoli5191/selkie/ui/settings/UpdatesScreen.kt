package app.brokoli5191.selkie.ui.settings

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.UpdateInterval
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ConnectedChoiceRow
import app.brokoli5191.selkie.ui.component.DownloadProgress
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.PickerRow
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.QuietButton
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.details.MessageDialog
import app.brokoli5191.selkie.ui.text.percentText
import app.brokoli5191.selkie.ui.text.sizeText
import app.brokoli5191.selkie.ui.theme.counting
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.UpdateProblem

interface UpdatesActions {
    fun back()

    fun lookForApp()

    fun offerPreReleases(isOn: Boolean)

    fun downloadApp()

    fun cancelDownload()

    fun installApp()

    /** Opens the page of Android on which the user can let Selkie install apps. */
    fun allowInstalling()

    fun openPage(url: String)

    /** Also installs a program that is not there. */
    fun update(tool: Tool)

    fun choose(channel: YtDlpChannel)

    fun removeGalleryDl()
}

/**
 * Says whether Selkie and the programs in it are current.
 *
 * @param canInstall whether Android lets Selkie install apps
 */
@Composable
fun UpdatesScreen(
    app: AppUpdateState,
    ytDlp: ToolState,
    galleryDl: ToolState,
    settings: Settings,
    canInstall: Boolean,
    actions: UpdatesActions,
    snackbars: SnackbarHostState,
) {
    val outdated = app.status as? AppStatus.Outdated
    val isReady = outdated?.apk == AppUpdates.Apk.Ready
    val notes = outdated?.let { releaseNotes(it.update.release.body.orEmpty()) }.orEmpty()
    Screen(
        title = stringResource(R.string.updates_title),
        subtitle = stringResource(R.string.updates_about),
        onBack = actions::back,
        mainAction =
            when {
                outdated == null || outdated.apk is AppUpdates.Apk.Loading -> null
                !isReady -> ({ DownloadButton(actions::downloadApp) })
                canInstall -> ({ InstallButton(actions::installApp) })
                else -> null
            },
        snackbars = snackbars,
    ) {
        if (isReady && !canInstall) {
            item(key = "not allowed") {
                Notice(
                    title = stringResource(R.string.app_update_not_allowed),
                    text = stringResource(R.string.app_update_not_allowed_desc),
                    icon = R.drawable.ic_install_mobile,
                    modifier = animatedItem().padding(bottom = 20.dp),
                    action = stringResource(R.string.open_settings),
                    onAction = actions::allowInstalling,
                )
            }
        }
        group {
            row(key = "app") { AppRow(app, actions) }
            if (notes.isNotEmpty()) {
                row(key = "notes") { NotesRow(notes, actions::openPage) }
            }
            row(key = Updates.App.key) {
                SwitchRow(
                    title = stringResource(R.string.app_update_daily),
                    text = stringResource(R.string.app_update_daily_desc),
                    checked = settings[Updates.App],
                    onCheckedChange = { settings[Updates.App] = it },
                )
            }
            row(key = Updates.AppPreReleases.key) {
                SwitchRow(
                    title = stringResource(R.string.app_update_pre_releases),
                    text = stringResource(R.string.app_update_pre_releases_desc),
                    checked = settings[Updates.AppPreReleases],
                    onCheckedChange = actions::offerPreReleases,
                )
            }
        }
        group {
            row(key = "yt-dlp") { YtDlpRow(ytDlp) { actions.update(Tool.YtDlp) } }
            row(key = Updates.Channel.key) {
                ConnectedChoiceRow(
                    title = stringResource(R.string.yt_dlp_channel),
                    text = stringResource(settings[Updates.Channel].explanation),
                    options = YtDlpChannel.entries,
                    selected = settings[Updates.Channel],
                    onSelect = actions::choose,
                    label = { stringResource(it.label) },
                )
            }
        }
        group {
            row(key = "gallery-dl") {
                GalleryDlRow(galleryDl) { actions.update(Tool.GalleryDl) }
            }
            if (galleryDl.version != null) {
                row(key = "remove gallery-dl") {
                    ActionRow(
                        title = stringResource(R.string.gallery_dl_remove),
                        onClick = actions::removeGalleryDl,
                        text = stringResource(R.string.gallery_dl_remove_desc),
                        enabled = galleryDl.status != ToolStatus.Checking,
                    )
                }
            }
        }
        heading(R.string.tools_both)
        group {
            row(key = Updates.Interval.key) {
                PickerRow(
                    title = stringResource(R.string.tools_automatic),
                    options = listOf(null) + UpdateInterval.entries,
                    selected = settings.toolInterval,
                    onSelect = { settings.toolInterval = it },
                    label = { stringResource(it.label) },
                )
            }
            row(key = Updates.SelfHealing.key) {
                SwitchRow(
                    title = stringResource(R.string.self_healing),
                    text = stringResource(R.string.self_healing_desc),
                    checked = settings[Updates.SelfHealing],
                    onCheckedChange = { settings[Updates.SelfHealing] = it },
                )
            }
        }
    }
}

@Composable
private fun DownloadButton(onClick: () -> Unit) {
    MainButton(stringResource(R.string.download), onClick, icon = R.drawable.ic_download)
}

@Composable
private fun InstallButton(onClick: () -> Unit) {
    MainButton(
        stringResource(R.string.install),
        onClick,
        icon = R.drawable.ic_install_mobile,
    )
}

@Composable
private fun RowPlace.AppRow(app: AppUpdateState, actions: UpdatesActions) {
    val name = stringResource(R.string.selkie)
    val version = stringResource(R.string.version_number, app.version)
    val look: @Composable () -> Unit = {
        QuietButton(stringResource(R.string.app_update_look), actions::lookForApp)
    }
    when (val status = app.status) {
        is AppStatus.NotChecked ->
            StatusRow("$name ${app.version}", lastCheckText(status.lastCheck), content = look)
        AppStatus.Checking ->
            StatusRow("$name ${app.version}", stringResource(R.string.update_looking)) {
                Loading()
            }
        AppStatus.Current ->
            StatusRow(stringResource(R.string.app_update_none), version, content = look)
        is AppStatus.CheckFailed ->
            StatusRow(
                title = stringResource(R.string.app_update_check_failed),
                text = "${status.problem.text(GITHUB)}\n$version",
                content = look,
            )
        is AppStatus.Outdated -> NewVersionRow(app, status, actions)
    }
}

@Composable
private fun RowPlace.NewVersionRow(
    app: AppUpdateState,
    status: AppStatus.Outdated,
    actions: UpdatesActions,
) {
    val version = status.update.version.toString()
    val size =
        stringResource(
            R.string.app_update_out_desc,
            sizeText(status.update.asset.size),
            app.version,
        )
    when (val apk = status.apk) {
        AppUpdates.Apk.Missing -> StatusRow(stringResource(R.string.app_update_out, version), size)
        is AppUpdates.Apk.Loading ->
            StatusRow(stringResource(R.string.app_update_out, version), size) {
                LoadingApk(apk.percent / 100f, actions::cancelDownload)
            }
        is AppUpdates.Apk.Failed ->
            StatusRow(
                title = stringResource(R.string.app_update_not_downloaded, version),
                text = apk.problem.text(GITHUB),
            )
        AppUpdates.Apk.Ready ->
            StatusRow(
                title = stringResource(R.string.app_update_ready, version),
                text =
                    if (app.isDownloading) stringResource(R.string.app_update_stops_downloads)
                    else stringResource(R.string.app_update_installed, app.version),
            )
    }
}

@Composable
private fun LoadingApk(fraction: Float, onCancel: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = percentText(fraction),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.displaySmallEmphasized.counting(),
            )
            IconAction(
                icon = R.drawable.ic_close,
                label = stringResource(R.string.cancel),
                onClick = onCancel,
                modifier = Modifier.offset(x = 12.dp),
            )
        }
        DownloadProgress(fraction, isRunning = true, Modifier.padding(top = 10.dp))
    }
}

/** What the people who make Selkie have written about the new version. */
@Composable
private fun RowPlace.NotesRow(notes: String, onLink: (String) -> Unit) {
    val style =
        MarkdownStyle(
            heading = MaterialTheme.typography.titleSmall.toSpanStyle(),
            link =
                SpanStyle(
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                ),
        )
    val open by rememberUpdatedState(onLink)
    val text = remember(notes, style) { markdownText(notes, style) { open(it) } }
    PlainRow {
        Column {
            Text(
                text = stringResource(R.string.app_update_whats_new),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = text,
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** yt-dlp comes with Selkie, so it is only missing until it is unpacked. */
@Composable
private fun RowPlace.YtDlpRow(ytDlp: ToolState, onUpdate: () -> Unit) {
    val name = stringResource(R.string.yt_dlp)
    val status = ytDlp.status
    if (ytDlp.version != null) {
        ToolRow(name, ytDlp.version, status, GITHUB, onUpdate)
    } else {
        StatusRow(
            title =
                stringResource(
                    if (status is ToolStatus.Failed) R.string.tool_not_updated
                    else R.string.yt_dlp_not_unpacked,
                ),
            text = status.text(name, GITHUB),
        ) {
            if (status.isBusy) Loading() else UpdateButton(onUpdate)
        }
    }
}

@Composable
private fun RowPlace.GalleryDlRow(galleryDl: ToolState, onInstall: () -> Unit) {
    val name = stringResource(R.string.gallery_dl)
    val status = galleryDl.status
    val install: @Composable () -> Unit = {
        QuietButton(stringResource(R.string.install), onInstall)
    }
    when {
        galleryDl.version != null ->
            ToolRow(name, galleryDl.version, status, PYPI, onUpdate = onInstall)

        status.isBusy ->
            StatusRow(
                title = stringResource(R.string.state_installing_gallery_dl),
                text = stringResource(R.string.gallery_dl_missing_desc),
            ) {
                Loading()
            }

        status !is ToolStatus.Failed ->
            StatusRow(
                title = stringResource(R.string.gallery_dl_missing),
                text = stringResource(R.string.gallery_dl_missing_desc),
                content = install,
            )

        status.problem is UpdateProblem.DoesNotStart ->
            StatusRow(
                title = stringResource(R.string.problem_does_not_start),
                text = stringResource(R.string.problem_does_not_start_msg),
            ) {
                WithDetails(status.problem, install)
            }

        else ->
            StatusRow(
                title = stringResource(R.string.problem_not_installed),
                text = status.problem.text(PYPI),
                content = install,
            )
    }
}

/** @param server where the updates come from */
@Composable
private fun RowPlace.ToolRow(
    name: String,
    version: String,
    status: ToolStatus,
    server: String,
    onUpdate: () -> Unit,
) {
    val text = status.text(name, server)
    val versionText = stringResource(R.string.version_number, version)
    val update: @Composable () -> Unit = { UpdateButton(onUpdate) }
    when (status) {
        is ToolStatus.NotChecked -> StatusRow("$name $version", text, content = update)
        ToolStatus.Checking,
        ToolStatus.Updating -> StatusRow("$name $version", text) { Loading() }
        ToolStatus.Waiting ->
            StatusRow(stringResource(R.string.yt_dlp_waiting), "$text\n$versionText")
        ToolStatus.Current,
        ToolStatus.Installed,
        ToolStatus.Updated -> StatusRow(text, versionText, content = update)
        is ToolStatus.Failed ->
            StatusRow(
                title = stringResource(R.string.tool_not_updated),
                text = "$text\n$versionText",
            ) {
                WithDetails(status.problem, update)
            }
    }
}

/** Puts a way to the words of the program next to [button] if it does not start. */
@Composable
private fun WithDetails(problem: UpdateProblem, button: @Composable () -> Unit) {
    var showsMessage by rememberSaveable { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        button()
        if (problem is UpdateProblem.DoesNotStart) {
            QuietButton(stringResource(R.string.details), onClick = { showsMessage = true })
        }
    }
    if (showsMessage && problem is UpdateProblem.DoesNotStart) {
        MessageDialog(problem.message, onDismiss = { showsMessage = false })
    }
}

@Composable
private fun UpdateButton(onClick: () -> Unit) {
    QuietButton(stringResource(R.string.tool_update_now), onClick)
}

private val ToolStatus.isBusy: Boolean
    get() = this == ToolStatus.Checking || this == ToolStatus.Updating

@Composable
@ReadOnlyComposable
private fun ToolStatus.text(name: String, server: String): String =
    when (this) {
        is ToolStatus.NotChecked -> lastCheckText(lastCheck)
        ToolStatus.Checking -> stringResource(R.string.update_looking)
        ToolStatus.Updating -> stringResource(R.string.state_updating_yt_dlp)
        ToolStatus.Waiting -> stringResource(R.string.yt_dlp_waiting_desc)
        ToolStatus.Current -> stringResource(R.string.tool_current, name)
        ToolStatus.Installed -> stringResource(R.string.tool_installed, name)
        ToolStatus.Updated -> stringResource(R.string.tool_updated, name)
        is ToolStatus.Failed -> problem.text(server)
    }

/**
 * Says whether a program is current. A screen reader says it as well when that changes.
 *
 * @param content what can be done about it, or how far that is
 */
@Composable
private fun RowPlace.StatusRow(
    title: String,
    text: String,
    content: (@Composable () -> Unit)? = null,
) {
    PlainRow {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Column(
                Modifier.semantics(mergeDescendants = true) {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = text,
                    modifier = Modifier.padding(top = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (content != null) {
                Box(
                    modifier = Modifier.padding(top = 14.dp).heightIn(min = 52.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    content()
                }
            }
        }
    }
}

/** @param time in milliseconds since 1970, or 0 for never */
@Composable
@ReadOnlyComposable
private fun lastCheckText(time: Long): String =
    if (time == 0L) {
        stringResource(R.string.update_never_checked)
    } else {
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR
        val date = DateUtils.formatDateTime(LocalContext.current, time, flags)
        stringResource(R.string.update_last_check, date)
    }

/** @param server where the update should have come from */
@Composable
@ReadOnlyComposable
private fun UpdateProblem.text(server: String): String =
    when (this) {
        UpdateProblem.Offline -> stringResource(R.string.update_problem_offline, server)
        UpdateProblem.Refused -> stringResource(R.string.update_problem_refused, server)
        UpdateProblem.Damaged -> stringResource(R.string.update_problem_damaged, server)
        UpdateProblem.PhoneFull -> stringResource(R.string.update_problem_full)
        is UpdateProblem.DoesNotStart -> stringResource(R.string.update_problem_does_not_start)
        is UpdateProblem.Unknown -> stringResource(R.string.update_problem_unknown, message)
    }

@get:StringRes
private val YtDlpChannel.label: Int
    get() =
        when (this) {
            YtDlpChannel.Nightly -> R.string.yt_dlp_nightly
            YtDlpChannel.Stable -> R.string.stable_channel
        }

@get:StringRes
private val YtDlpChannel.explanation: Int
    get() =
        when (this) {
            YtDlpChannel.Nightly -> R.string.yt_dlp_nightly_desc
            YtDlpChannel.Stable -> R.string.yt_dlp_stable_desc
        }

@get:StringRes
private val UpdateInterval?.label: Int
    get() =
        when (this) {
            null -> R.string.off
            UpdateInterval.Day -> R.string.every_day
            UpdateInterval.Week -> R.string.every_week
            UpdateInterval.Month -> R.string.every_month
        }

private const val GITHUB = "GitHub"
private const val PYPI = "pypi.org"
