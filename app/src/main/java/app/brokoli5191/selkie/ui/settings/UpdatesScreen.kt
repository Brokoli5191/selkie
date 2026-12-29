package app.brokoli5191.selkie.ui.settings

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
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
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.UpdateInterval
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ButtonPair
import app.brokoli5191.selkie.ui.component.ChangingText
import app.brokoli5191.selkie.ui.component.ConnectedChoiceRow
import app.brokoli5191.selkie.ui.component.Emblem
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.PickerRow
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.QuietButton
import app.brokoli5191.selkie.ui.component.RoundIcon
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.Tint
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.component.isNarrow
import app.brokoli5191.selkie.ui.component.latest
import app.brokoli5191.selkie.ui.details.MessageDialog
import app.brokoli5191.selkie.ui.text.advice
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.inset
import app.brokoli5191.selkie.ui.update.AppStatus
import app.brokoli5191.selkie.ui.update.AppUpdateActions
import app.brokoli5191.selkie.ui.update.AppUpdateState
import app.brokoli5191.selkie.ui.update.GITHUB
import app.brokoli5191.selkie.ui.update.UpdateCard
import app.brokoli5191.selkie.ui.update.text
import app.brokoli5191.selkie.update.UpdateProblem

interface UpdatesActions : AppUpdateActions {
    fun back()

    fun lookForApp()

    fun offerPreReleases(isOn: Boolean)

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
    val offer = app.status as? AppStatus.Outdated
    val notes = offer?.let { releaseNotes(it.update.release.body.orEmpty()) }.orEmpty()
    Screen(
        title = stringResource(R.string.updates_title),
        onBack = actions::back,
        snackbars = snackbars,
    ) {
        if (offer != null) {
            item(key = "offer") {
                UpdateCard(
                    app = app,
                    offer = offer,
                    canInstall = canInstall,
                    actions = actions,
                    modifier = animatedItem().padding(bottom = 20.dp),
                    isMain = true,
                )
            }
        }
        group {
            if (offer == null) row(key = "app") { AppRow(app, actions::lookForApp) }
            if (notes.isNotEmpty()) {
                row(key = "notes") { NotesRow(notes, actions::openPage) }
            }
            row(key = Updates.App.key) {
                SwitchRow(
                    title = stringResource(R.string.app_update_automatic),
                    checked = settings[Updates.App],
                    onCheckedChange = { settings[Updates.App] = it },
                    icon = R.drawable.ic_update,
                )
            }
            row(key = Updates.AppPreReleases.key) {
                SwitchRow(
                    title = stringResource(R.string.app_update_pre_releases),
                    text = stringResource(R.string.app_update_pre_releases_desc),
                    checked = settings[Updates.AppPreReleases],
                    onCheckedChange = actions::offerPreReleases,
                    icon = R.drawable.ic_experiment,
                )
            }
        }
        group {
            row(key = "yt-dlp") { YtDlpRow(ytDlp) { actions.update(Tool.YtDlp) } }
            row(key = Updates.Channel.key) {
                ConnectedChoiceRow(
                    title = stringResource(R.string.yt_dlp_channel),
                    text = stringResource(settings[Updates.Channel].explanation),
                    icon = R.drawable.ic_label,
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
                        icon = R.drawable.ic_delete,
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
                    icon = R.drawable.ic_update,
                )
            }
            row(key = Updates.SelfHealing.key) {
                SwitchRow(
                    title = stringResource(R.string.self_healing),
                    text = stringResource(R.string.self_healing_desc),
                    checked = settings[Updates.SelfHealing],
                    onCheckedChange = { settings[Updates.SelfHealing] = it },
                    icon = R.drawable.ic_build,
                )
            }
        }
    }
}

@Composable
private fun RowPlace.AppRow(app: AppUpdateState, onLook: () -> Unit) {
    val name = stringResource(R.string.selkie)
    val version = stringResource(R.string.version_number, app.version)
    val status = app.status
    // Has a card of its own.
    if (status is AppStatus.Outdated) return
    // Looking again does not make it wrong, so only the line below changes.
    val last = latest(status.takeIf { it != AppStatus.Checking })
    StatusRow(
        face = { Emblem(Modifier.size(FaceSize)) },
        title =
            when {
                last == AppStatus.Current -> stringResource(R.string.app_update_none)
                last is AppStatus.CheckFailed -> stringResource(R.string.app_update_check_failed)
                else -> "$name ${app.version}"
            },
        text =
            when (status) {
                is AppStatus.NotChecked -> lastCheckText(status.lastCheck)
                AppStatus.Checking ->
                    stringResource(R.string.update_looking)
                        .withVersion(version, last is AppStatus.CheckFailed)
                is AppStatus.CheckFailed -> "${status.problem.text(GITHUB)}\n$version"
                is AppStatus.Skipped ->
                    stringResource(R.string.app_update_skipped, status.version.toString())
                else -> version
            },
        isBusy = status == AppStatus.Checking,
    ) {
        CardButton(R.string.app_update_look, R.drawable.ic_refresh, onLook)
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
    val face: @Composable () -> Unit = {
        RoundIcon(R.drawable.ic_play_arrow, Tint.First, size = FaceSize)
    }
    val status = ytDlp.status
    if (ytDlp.version != null) {
        ToolRow(face, name, ytDlp.version, status, GITHUB, onUpdate)
    } else {
        val hasFailed = latest(status.takeIf { !it.isBusy }) is ToolStatus.Failed
        StatusRow(
            face = face,
            title =
                stringResource(
                    if (hasFailed) R.string.tool_not_updated else R.string.yt_dlp_not_unpacked,
                ),
            // Before that there is nothing that could have been checked.
            text = if (status is ToolStatus.NotChecked) null else status.text(name, GITHUB),
            isBusy = status.isBusy,
        ) {
            UpdateButton(onUpdate)
        }
    }
}

@Composable
private fun RowPlace.GalleryDlRow(galleryDl: ToolState, onInstall: () -> Unit) {
    val name = stringResource(R.string.gallery_dl)
    val face: @Composable () -> Unit = {
        RoundIcon(R.drawable.ic_image, Tint.Third, size = FaceSize)
    }
    val status = galleryDl.status
    if (galleryDl.version != null) {
        ToolRow(face, name, galleryDl.version, status, PYPI, onUpdate = onInstall)
        return
    }
    val problem = (status as? ToolStatus.Failed)?.problem
    // A download that needs it says the same.
    val error =
        (problem as? UpdateProblem.DoesNotStart)?.run {
            TaskError(category, message, TaskError.Step.Install, Tool.GalleryDl)
        }
    StatusRow(
        face = face,
        title =
            stringResource(
                when {
                    status.isBusy -> R.string.state_installing_gallery_dl
                    problem == null -> R.string.gallery_dl_missing
                    error != null -> error.title
                    else -> R.string.problem_not_installed
                },
            ),
        text =
            when {
                problem == null -> stringResource(R.string.gallery_dl_missing_desc)
                error != null -> error.advice(isNewest = true)
                else -> problem.text(PYPI)
            },
        isBusy = status.isBusy,
    ) {
        ButtonAndDetails(problem, R.string.install, R.drawable.ic_download, onInstall)
    }
}

/** @param server where the updates come from */
@Composable
private fun RowPlace.ToolRow(
    face: @Composable () -> Unit,
    name: String,
    version: String,
    status: ToolStatus,
    server: String,
    onUpdate: () -> Unit,
) {
    val text = status.text(name, server)
    val versionText = stringResource(R.string.version_number, version)
    // Looking again does not make it wrong, so only the line below changes.
    val last = latest(status.takeIf { !it.isBusy })
    // The button would only do what is going to happen anyway.
    val isWaiting = status == ToolStatus.Waiting
    StatusRow(
        face = face,
        title =
            when {
                status == ToolStatus.Waiting -> stringResource(R.string.yt_dlp_waiting)
                last is ToolStatus.Failed -> stringResource(R.string.tool_not_updated)
                last != null && last.isGood -> last.text(name, server)
                else -> "$name $version"
            },
        text =
            when (status) {
                is ToolStatus.NotChecked -> text
                ToolStatus.Checking,
                ToolStatus.Updating -> text.withVersion(versionText, last is ToolStatus.Failed)
                ToolStatus.Waiting,
                is ToolStatus.Failed -> "$text\n$versionText"
                else -> versionText
            },
        isBusy = status.isBusy,
        button =
            if (isWaiting) null
            else {
                {
                    ButtonAndDetails(
                        problem = (status as? ToolStatus.Failed)?.problem,
                        text = R.string.tool_update_now,
                        icon = R.drawable.ic_system_update_alt,
                        onClick = onUpdate,
                    )
                }
            },
    )
}

/** Puts a way to the words of the program next to the button if it does not start. */
@Composable
private fun ButtonAndDetails(
    problem: UpdateProblem?,
    @StringRes text: Int,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
) {
    if (problem !is UpdateProblem.DoesNotStart) return CardButton(text, icon, onClick)
    var showsMessage by rememberSaveable { mutableStateOf(false) }
    ButtonPair(
        quiet = PairedAction(stringResource(R.string.details), onClick = { showsMessage = true }),
        strong = PairedAction(stringResource(text), icon, onClick = onClick),
        quietColor = MaterialTheme.colorScheme.inset,
    )
    if (showsMessage) MessageDialog(problem.message, onDismiss = { showsMessage = false })
}

@Composable
private fun UpdateButton(onClick: () -> Unit) {
    CardButton(R.string.tool_update_now, R.drawable.ic_system_update_alt, onClick)
}

/** A button that fills the card below what is said there. */
@Composable
private fun CardButton(@StringRes text: Int, @DrawableRes icon: Int, onClick: () -> Unit) {
    QuietButton(
        text = stringResource(text),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        icon = icon,
        shapes = SelkieShapes.ButtonInCard,
    )
}

private val ToolStatus.isBusy: Boolean
    get() = this == ToolStatus.Checking || this == ToolStatus.Updating

private val ToolStatus.isGood: Boolean
    get() = this == ToolStatus.Current || this == ToolStatus.Installed || this == ToolStatus.Updated

/** The version stands below what has gone wrong, and it stays there while Selkie tries again. */
private fun String.withVersion(version: String, hasFailed: Boolean): String =
    if (hasFailed) "$this\n$version" else this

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
 * @param face a picture of the program
 * @param isBusy whether something is on its way. The place of the button shows that then.
 * @param button what can be done about it, as wide as the row
 */
@Composable
private fun RowPlace.StatusRow(
    face: @Composable () -> Unit,
    title: String,
    text: String?,
    isBusy: Boolean,
    button: (@Composable () -> Unit)?,
) {
    PlainRow(padding = PaddingValues(CardGap)) {
        Column {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(start = 10.dp, top = 10.dp, end = 10.dp)
                        .padding(bottom = if (button == null) 10.dp else 18.dp)
                        .semantics(mergeDescendants = true) {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isNarrow) face()
                Column(Modifier.weight(1f)) {
                    ChangingText(title, style = MaterialTheme.typography.titleLarge)
                    if (text != null) {
                        ChangingText(
                            text = text,
                            modifier = Modifier.padding(top = 2.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (button != null) ButtonOrWait(isBusy, button)
        }
    }
}

/** Nothing below it jumps when the button gives way to the sign that something is on its way. */
@Composable
private fun ButtonOrWait(isBusy: Boolean, button: @Composable () -> Unit) {
    val motion = curves
    AnimatedContent(
        targetState = isBusy,
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec()).togetherWith(fadeOut(motion.fastEffectsSpec()))
        },
    ) { isWaiting ->
        if (isWaiting) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(56.dp)
                        .clip(SelkieShapes.InCard)
                        .background(MaterialTheme.colorScheme.inset),
                contentAlignment = Alignment.Center,
            ) {
                Loading()
            }
        } else {
            button()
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

private const val PYPI = "pypi.org"
private val FaceSize = 56.dp
