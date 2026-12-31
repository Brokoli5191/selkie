package app.brokoli5191.selkie.ui.details

import android.content.res.Resources
import android.icu.text.MeasureFormat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.MediaStream
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.isFinal
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.links.websiteName
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.service.label
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.DialogCheck
import app.brokoli5191.selkie.ui.component.DividingText
import app.brokoli5191.selkie.ui.component.MediaPreview
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.QuietButton
import app.brokoli5191.selkie.ui.component.RowGroup
import app.brokoli5191.selkie.ui.component.RowGroupScope
import app.brokoli5191.selkie.ui.component.StopButton
import app.brokoli5191.selkie.ui.component.StrongButton
import app.brokoli5191.selkie.ui.component.countsEveryTap
import app.brokoli5191.selkie.ui.component.experimental.SheetScope
import app.brokoli5191.selkie.ui.component.hiddenEnds
import app.brokoli5191.selkie.ui.component.isLow
import app.brokoli5191.selkie.ui.component.isNarrow
import app.brokoli5191.selkie.ui.component.picture
import app.brokoli5191.selkie.ui.component.roundEnds
import app.brokoli5191.selkie.ui.format.codecName
import app.brokoli5191.selkie.ui.text.advice
import app.brokoli5191.selkie.ui.text.headline
import app.brokoli5191.selkie.ui.text.joined
import app.brokoli5191.selkie.ui.text.lengthText
import app.brokoli5191.selkie.ui.text.missingText
import app.brokoli5191.selkie.ui.text.momentText
import app.brokoli5191.selkie.ui.text.sizeText
import app.brokoli5191.selkie.ui.text.timeText
import app.brokoli5191.selkie.ui.theme.sheet

/** What can be done with something in the history, wherever it is shown. */
interface EntryActions {
    /** Opens the first one that is still there. */
    fun open(files: List<String>)

    fun share(files: List<String>)

    fun openPage(url: String)

    fun copyLink(url: String)

    fun download(url: String)

    /** Asks before it does something. */
    fun remove(entry: HistoryEntry)
}

/** The same together with what can be done with something in the queue. */
interface DetailsActions : EntryActions {
    fun cancel(task: Task)

    fun restart(task: Task)

    /** Does not wait any longer for enough room or for the next attempt. */
    fun tryNow(task: Task)

    /** Does what helps against the error of [task]. */
    fun fix(task: Task, remedy: Remedy)

    fun showLog(task: Task)

    fun copyReport(task: Task)

    /** Asks before it does something. */
    fun remove(task: Task)
}

/** Everything about something in the history, for a sheet. */
@Composable
fun EntryDetails(
    entry: HistoryEntry,
    isFileGone: Boolean,
    actions: EntryActions,
    sheet: SheetScope,
) {
    val files = entry.files.map { it.path }
    val context = LocalContext.current
    val places = remember(context, files) { SavedFiles(context).placesOf(files) }
    val hasFile = files.isNotEmpty() && !isFileGone
    val url = entry.link
    DetailsPage(
        // Without an address, there was only the picture in the file.
        picture = entry.picture.takeUnless { isFileGone && entry.thumbnailUrl.isEmpty() },
        type = entry.types.firstOrNull(),
        title = entry.title,
        uploader = entry.uploader,
        notice = { MissingFiles(entry.missing) },
        facts =
            factsOf(
                R.string.date to entry.finishedAt?.let { momentText(it) },
                R.string.website to entry.websiteName,
                R.string.duration to entry.duration?.let { lengthText(it) },
                R.string.size to entry.size?.let { sizeText(it) },
                R.string.saved_as to places.joinToString("\n"),
            ),
        mainActions =
            when {
                hasFile -> {
                    { FileButtons(sheet, files, actions) }
                }

                url.isNotEmpty() -> {
                    {
                        StrongButton(
                            text = stringResource(R.string.download_again),
                            onClick = { sheet.close { actions.download(url) } },
                            modifier = Modifier.weight(1f),
                            icon = R.drawable.ic_download,
                        )
                    }
                }

                else -> null
            },
    ) {
        if (url.isNotEmpty()) {
            if (hasFile) {
                action(sheet, R.string.download_again, R.drawable.ic_download) {
                    actions.download(url)
                }
            }
            linkActions(sheet, url, actions)
        }
        action(sheet, R.string.remove, R.drawable.ic_delete) { actions.remove(entry) }
    }
}

/**
 * Everything about something in the queue, for a sheet.
 *
 * @param sizeSoFar how much there is already of a stopped download, in bytes
 */
@Composable
fun TaskDetails(
    task: Task,
    actions: DetailsActions,
    sheet: SheetScope,
    sizeSoFar: Long = 0,
) {
    val state = task.state
    val info = task.info
    DetailsPage(
        picture = task.picture,
        type = task.types.firstOrNull(),
        title = task.title,
        uploader = info.uploader,
        notice = {
            if (state is TaskState.Failed) {
                Notice(
                    text = state.error.advice(task.wasRepaired),
                    icon = state.error.icon,
                    modifier = Modifier.padding(bottom = 16.dp),
                    title = state.error.headline(),
                    kind = state.error.kind,
                )
            }
            if (state is TaskState.WaitingForSpace) {
                Notice(
                    text = stringResource(R.string.goes_on_with_space),
                    icon = R.drawable.ic_hard_drive,
                    modifier = Modifier.padding(bottom = 16.dp),
                    title = state.missingText() ?: stringResource(R.string.state_waiting_for_space),
                )
            }
            if (state is TaskState.Completed) MissingFiles(state.missing)
        },
        facts =
            factsOf(
                R.string.website to task.websites.joined(),
                R.string.duration to info.duration?.let { lengthText(it) },
                R.string.format to info.streams.map { it.describe() }.joinToString("\n"),
                R.string.size to
                    task.size?.let {
                        if (!task.isSizeEstimate) sizeText(it)
                        else stringResource(R.string.about_size, sizeText(it))
                    },
                R.string.already_there to
                    sizeSoFar
                        .takeIf { it >= WORTH_MENTIONING && state.isStopped }
                        ?.let {
                            sizeText(it)
                        },
            ),
        mainActions = mainActions(task, actions, sheet),
    ) {
        if (task.isHeldBack) {
            action(sheet, R.string.try_now, R.drawable.ic_refresh) { actions.tryNow(task) }
        }
        // Whatever the button above is good for need not be here once more.
        val canRetry = state is TaskState.Failed && !state.error.category.isFinal
        if (canRetry && task.remedy != Remedy.Retry) {
            action(sheet, R.string.retry, R.drawable.ic_refresh) { actions.restart(task) }
        }
        if (state is TaskState.WaitingForSpace) {
            action(sheet, R.string.try_now, R.drawable.ic_refresh) { actions.tryNow(task) }
        }
        action(sheet, R.string.show_logs, R.drawable.ic_article) { actions.showLog(task) }
        if (state is TaskState.Failed) {
            action(sheet, R.string.copy_error_report, R.drawable.ic_content_copy) {
                actions.copyReport(task)
            }
        }
        linkActions(sheet, task.pageUrl, actions)
        action(sheet, R.string.remove, R.drawable.ic_delete) { actions.remove(task) }
    }
}

/** What the buttons below the title do, or null if there is nothing that helps. */
private fun mainActions(
    task: Task,
    actions: DetailsActions,
    sheet: SheetScope,
): (@Composable FlowRowScope.() -> Unit)? =
    when (val state = task.state) {
        is TaskState.Completed ->
            if (state.files.isEmpty()) null
            else {
                { FileButtons(sheet, state.files, actions) }
            }

        is TaskState.Failed ->
            task.remedy?.let { remedy ->
                {
                    StrongButton(
                        text = stringResource(remedy.label),
                        onClick = { sheet.close { actions.fix(task, remedy) } },
                        modifier = Modifier.weight(1f),
                        icon = remedy.icon,
                    )
                }
            }

        is TaskState.Canceled -> {
            {
                StrongButton(
                    text = stringResource(R.string.resume),
                    onClick = { sheet.close { actions.restart(task) } },
                    modifier = Modifier.weight(1f),
                    icon = R.drawable.ic_download,
                )
            }
        }

        is TaskState.WaitingForSpace -> {
            {
                StrongButton(
                    text = stringResource(R.string.free_up_space),
                    onClick = { sheet.close { actions.fix(task, Remedy.FreeSpace) } },
                    modifier = Modifier.weight(1f),
                    icon = Remedy.FreeSpace.icon,
                )
                StopButton(
                    task,
                    { sheet.close { actions.cancel(task) } },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        else -> {
            {
                StopButton(
                    task,
                    { sheet.close { actions.cancel(task) } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

/** A command can have links to several websites. */
private val Task.websites: List<String>
    get() = url.lines().map { websiteName(info.extractor, it) }.distinct()

/** Leaves out what nobody knows. */
private fun factsOf(vararg facts: Pair<Int, String?>): List<Pair<Int, String>> =
    facts.mapNotNull { (name, value) ->
        value?.ifEmpty { null }?.let { name to it }
    }

/** Nobody would notice otherwise that a post had more to offer. */
@Composable
private fun MissingFiles(count: Int) {
    if (count == 0) return
    Notice(
        text = pluralStringResource(R.plurals.files_not_downloaded, count, count),
        icon = R.drawable.ic_info,
        modifier = Modifier.padding(bottom = 16.dp),
    )
}

/** @param mainActions the buttons below the title, or null if there is nothing to do */
@Composable
private fun DetailsPage(
    picture: Any?,
    type: MediaType?,
    title: String,
    uploader: String,
    facts: List<Pair<Int, String>>,
    mainActions: (@Composable FlowRowScope.() -> Unit)?,
    notice: @Composable () -> Unit = {},
    actions: RowGroupScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val margins = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)
    Column(
        Modifier.roundEnds(scroll.hiddenEnds, MaterialTheme.colorScheme.sheet, margins)
            .verticalScroll(scroll)
            .padding(margins),
    ) {
        if (picture == null) {
            Title(title, uploader, Modifier.padding(horizontal = 8.dp, vertical = 16.dp))
        } else if (isLow && !isNarrow) {
            Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                MediaPreview(picture, type, Modifier.width(152.dp).aspectRatio(16f / 9))
                Title(title, uploader, Modifier.padding(start = 16.dp, end = 8.dp))
            }
        } else {
            val width = if (isLow) Modifier.width(152.dp) else Modifier.fillMaxWidth()
            MediaPreview(picture, type, width.aspectRatio(16f / 9))
            Title(title, uploader, Modifier.padding(horizontal = 8.dp, vertical = 16.dp))
        }
        notice()
        if (mainActions != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = mainActions,
            )
        }
        RowGroup(rows = actions)
        Facts(facts, Modifier.padding(horizontal = 8.dp).padding(top = 20.dp, bottom = 8.dp))
    }
}

/** Without a card, because what lies on one can be tapped. */
@Composable
private fun Facts(facts: List<Pair<Int, String>>, modifier: Modifier) {
    SelectionContainer(modifier.countsEveryTap()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            facts.forEach { (name, value) ->
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                    Text(
                        text = stringResource(name),
                        modifier = Modifier.weight(0.3f).padding(end = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = value,
                        modifier = Modifier.weight(0.7f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun Title(title: String, uploader: String, modifier: Modifier) {
    SelectionContainer(modifier.countsEveryTap()) {
        Column {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            if (uploader.isNotEmpty()) {
                Text(
                    text = uploader,
                    modifier = Modifier.padding(top = 2.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun FlowRowScope.FileButtons(
    sheet: SheetScope,
    files: List<String>,
    actions: EntryActions,
) {
    StrongButton(
        text = stringResource(R.string.open),
        onClick = { sheet.close { actions.open(files) } },
        modifier = Modifier.weight(1f),
        icon = R.drawable.ic_open_in_new,
    )
    QuietButton(
        text = stringResource(R.string.share),
        onClick = { sheet.close { actions.share(files) } },
        modifier = Modifier.weight(1f),
        icon = R.drawable.ic_share,
    )
}

private fun RowGroupScope.linkActions(sheet: SheetScope, url: String, actions: EntryActions) {
    action(sheet, R.string.open_page, R.drawable.ic_public) { actions.openPage(url) }
    action(sheet, R.string.copy_link, R.drawable.ic_link) { actions.copyLink(url) }
}

private fun RowGroupScope.action(
    sheet: SheetScope,
    title: Int,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
) {
    row { ActionRow(stringResource(title), { sheet.close(onClick) }, icon = icon) }
}

/** For example "1080p, VP9, webm". An MP3 does not say twice what it is. */
@Composable
@ReadOnlyComposable
private fun MediaStream.describe(): String =
    listOfNotNull(
            resolution?.let { "${it}p" },
            codecName(videoCodec),
            codecName(audioCodec),
            extension.ifEmpty { null },
        )
        .distinctBy { it.lowercase() }
        .joined()

/** How much there is of a live stream, as far as anybody knows. */
data class Recorded(val seconds: Int?, val bytes: Long?)

/**
 * Asks before something leaves the list.
 *
 * @param fileCount how many finished files belong to it and are still there
 * @param count how many downloads leave the list
 * @param canUndo whether they can come back as long as their files are there, see [sayRemoved]
 * @param losesRecording whether a live stream has not been saved yet and will be gone as well
 * @param recorded how much of the stream that is
 * @param sizeSoFar what there is of unfinished files, in bytes. They are gone then.
 * @param keepsRecordings whether live streams that are not saved yet stay while the others go
 */
@Composable
fun RemoveDialog(
    fileCount: Int,
    size: Long?,
    onConfirm: (withFiles: Boolean) -> Unit,
    onDismiss: () -> Unit,
    count: Int = 1,
    canUndo: Boolean = false,
    losesRecording: Boolean = false,
    recorded: Recorded? = null,
    sizeSoFar: Long = 0,
    keepsRecordings: Boolean = false,
) {
    var withFiles by rememberSaveable { mutableStateOf(false) }
    CardDialog(
        title =
            when {
                losesRecording -> stringResource(R.string.delete_recording)
                count == 1 -> stringResource(R.string.remove_download)
                else -> pluralStringResource(R.plurals.remove_downloads, count, count)
            },
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text =
                    stringResource(
                        if (withFiles || losesRecording) R.string.delete else R.string.remove,
                    ),
                onClick = {
                    onDismiss()
                    onConfirm(withFiles)
                },
                isDestructive = !canUndo || withFiles || losesRecording,
            ),
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            recorded?.text()?.let { DividingText(it) }
            if (sizeSoFar >= WORTH_MENTIONING && !losesRecording) {
                DividingText(stringResource(R.string.deletes_what_is_there, sizeText(sizeSoFar)))
            }
            if (keepsRecordings) DividingText(stringResource(R.string.recordings_stay))
            if (fileCount > 0) {
                DialogCheck(
                    text =
                        if (fileCount == 1) stringResource(R.string.delete_file_too)
                        else pluralStringResource(R.plurals.delete_files_too, fileCount, fileCount),
                    checked = withFiles,
                    onCheckedChange = { withFiles = it },
                    explanation = size?.let { sizeText(it) },
                )
            }
        }
    }
}

/** Says that some downloads have left the list. For a while, this is the way to get them back. */
internal suspend fun SnackbarHostState.sayRemoved(
    count: Int,
    resources: Resources,
    onUndo: () -> Unit,
) {
    // Whoever removes one after the other can always take back the last one.
    currentSnackbarData?.dismiss()
    val answer =
        showSnackbar(
            message = resources.getQuantityString(R.plurals.history_removed, count, count),
            actionLabel = resources.getString(R.string.undo),
            duration = SnackbarDuration.Long,
        )
    if (answer == SnackbarResult.ActionPerformed) onUndo()
}

/** For example "It is 1 hour, 24 minutes long and 1.2 GB in size." */
@Composable
@ReadOnlyComposable
internal fun Recorded.text(): String? {
    val length = seconds?.let { timeText(it, MeasureFormat.FormatWidth.WIDE) }
    val size = bytes?.let { sizeText(it) }
    return when {
        length != null && size != null ->
            stringResource(R.string.recording_length_and_size, length, size)
        length != null -> stringResource(R.string.recording_length, length)
        size != null -> stringResource(R.string.recording_size, size)
        else -> null
    }
}

/** Nobody misses a cover or the first second of a song. In bytes. */
private const val WORTH_MENTIONING = 1_000_000L
