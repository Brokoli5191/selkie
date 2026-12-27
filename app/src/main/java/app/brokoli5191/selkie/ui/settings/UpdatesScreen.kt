package app.brokoli5191.selkie.ui.settings

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.UpdateInterval
import app.brokoli5191.selkie.settings.Updates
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

    fun updateYtDlp()

    fun choose(channel: YtDlpChannel)
}

/**
 * Says whether Selkie and yt-dlp are current.
 *
 * @param canInstall whether Android lets Selkie install apps
 */
@Composable
fun UpdatesScreen(
    app: AppUpdateState,
    ytDlp: YtDlpUpdateState,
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
            row(key = "yt-dlp") { YtDlpRow(ytDlp, actions::updateYtDlp) }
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
            row(key = Updates.Interval.key) {
                PickerRow(
                    title = stringResource(R.string.yt_dlp_automatic),
                    options = listOf(null) + UpdateInterval.entries,
                    selected = settings.ytDlpInterval,
                    onSelect = { settings.ytDlpInterval = it },
                    label = { stringResource(it.label) },
                )
            }
            row(key = Updates.SelfHealing.key) {
                SwitchRow(
                    title = stringResource(R.string.yt_dlp_self_healing),
                    text = stringResource(R.string.yt_dlp_self_healing_desc),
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
        stringResource(R.string.app_update_install),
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
                text = "${status.problem.text()}\n$version",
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
                text = apk.problem.text(),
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

@Composable
private fun RowPlace.YtDlpRow(ytDlp: YtDlpUpdateState, onUpdate: () -> Unit) {
    val name = stringResource(R.string.yt_dlp)
    val installed =
        if (ytDlp.version.isEmpty()) stringResource(R.string.yt_dlp_not_unpacked)
        else "$name ${ytDlp.version}"
    val version = stringResource(R.string.version_number, ytDlp.version)
    val update: @Composable () -> Unit = {
        QuietButton(stringResource(R.string.yt_dlp_update_now), onUpdate)
    }
    when (val status = ytDlp.status) {
        is YtDlpStatus.NotChecked ->
            StatusRow(installed, lastCheckText(status.lastCheck), content = update)
        YtDlpStatus.Checking ->
            StatusRow(installed, stringResource(R.string.update_looking)) { Loading() }
        YtDlpStatus.Updating ->
            StatusRow(installed, stringResource(R.string.yt_dlp_updating)) { Loading() }
        YtDlpStatus.Waiting ->
            StatusRow(
                title = stringResource(R.string.yt_dlp_waiting),
                text = "${stringResource(R.string.yt_dlp_waiting_desc)}\n$version",
            )
        YtDlpStatus.Current ->
            StatusRow(stringResource(R.string.yt_dlp_current), version, content = update)
        YtDlpStatus.Updated ->
            StatusRow(stringResource(R.string.yt_dlp_updated), version, content = update)
        is YtDlpStatus.Failed -> {
            val problem = status.problem.text()
            StatusRow(
                title = stringResource(R.string.yt_dlp_not_updated),
                // Maybe not even the first one could be unpacked.
                text = if (ytDlp.version.isEmpty()) problem else "$problem\n$version",
                content = update,
            )
        }
    }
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

@Composable
@ReadOnlyComposable
private fun UpdateProblem.text(): String =
    when (this) {
        UpdateProblem.Offline -> stringResource(R.string.update_problem_offline)
        UpdateProblem.Refused -> stringResource(R.string.update_problem_refused)
        UpdateProblem.Damaged -> stringResource(R.string.update_problem_damaged)
        UpdateProblem.PhoneFull -> stringResource(R.string.update_problem_full)
        UpdateProblem.DoesNotStart -> stringResource(R.string.update_problem_does_not_start)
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
            UpdateInterval.Month -> R.string.yt_dlp_every_month
        }
