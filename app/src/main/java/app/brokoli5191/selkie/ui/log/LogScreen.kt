package app.brokoli5191.selkie.ui.log

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.isFinal
import app.brokoli5191.selkie.errors.remedy
import app.brokoli5191.selkie.service.text
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.ui.component.ChangingText
import app.brokoli5191.selkie.ui.component.DownloadProgress
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.QuietButton
import app.brokoli5191.selkie.ui.component.RollingNumber
import app.brokoli5191.selkie.ui.component.ScreenFrame
import app.brokoli5191.selkie.ui.component.StopButton
import app.brokoli5191.selkie.ui.component.StrongButton
import app.brokoli5191.selkie.ui.component.contentMargin
import app.brokoli5191.selkie.ui.component.countsEveryTap
import app.brokoli5191.selkie.ui.component.paced
import app.brokoli5191.selkie.ui.component.rememberCopyMark
import app.brokoli5191.selkie.ui.text.joined
import app.brokoli5191.selkie.ui.text.lengthText
import app.brokoli5191.selkie.ui.text.percentText
import app.brokoli5191.selkie.ui.text.sizeText
import app.brokoli5191.selkie.ui.text.status
import app.brokoli5191.selkie.ui.text.timeLeftText
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.codeBlock
import app.brokoli5191.selkie.ui.theme.curves

interface LogActions {
    fun back()

    fun copy(log: LogText)

    fun share(log: LogText)

    fun cancel()

    fun restart()
}

/**
 * Everything that was printed for one task, and how it is doing.
 *
 * @param task null if it is not in the list any more
 * @param progress is read by itself, because it changes several times a second
 * @param text null while it is being read
 */
@Composable
fun LogScreen(
    task: Task?,
    progress: () -> Progress?,
    text: LogText?,
    actions: LogActions,
    snackbars: SnackbarHostState,
) {
    ScreenFrame(
        title = task?.title ?: stringResource(R.string.logs),
        onBack = actions::back,
        actions = {
            if (text != null && text.rows.isNotEmpty()) {
                val mark = rememberCopyMark()
                IconAction(
                    icon = mark.icon,
                    label = stringResource(R.string.log_copy),
                    onClick = {
                        actions.copy(text)
                        mark.copied()
                    },
                )
                IconAction(
                    icon = R.drawable.ic_share,
                    label = stringResource(R.string.share),
                    onClick = { actions.share(text) },
                )
            }
        },
        snackbars = snackbars,
    ) { padding ->
        val direction = LocalLayoutDirection.current
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                ),
        ) {
            // Large text in a small window must not leave the log without any space.
            val maxStateHeight = maxHeight / 2
            val margin = contentMargin()
            Column {
                if (task != null) {
                    TaskCard(
                        task = task,
                        progress = progress,
                        actions = actions,
                        modifier =
                            Modifier.heightIn(max = maxStateHeight)
                                .padding(start = margin, end = margin, bottom = 8.dp),
                    )
                }
                when {
                    text == null -> {}
                    text.rows.isEmpty() -> NoLog(isGone = task.hasLostLog)
                    else -> Log(text, margin, bottom = padding.calculateBottomPadding())
                }
            }
        }
    }
}

/** How the download is doing, and the one thing to do about that. */
@Composable
private fun TaskCard(
    task: Task,
    progress: () -> Progress?,
    actions: LogActions,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = SelkieShapes.Card,
        color = MaterialTheme.colorScheme.card,
    ) {
        BoxWithConstraints(Modifier.verticalScroll(rememberScrollState())) {
            val text = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
            if (maxWidth >= SideBySide * LocalDensity.current.fontScale) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TaskProgress(task, progress, text.weight(1f))
                    TaskAction(task, actions, Modifier.padding(CardGap))
                }
            } else {
                Column {
                    TaskProgress(task, progress, text)
                    TaskAction(
                        task = task,
                        actions = actions,
                        modifier =
                            Modifier.fillMaxWidth()
                                .padding(start = CardGap, end = CardGap, bottom = CardGap),
                    )
                }
            }
        }
    }
}

@Composable
private fun Task.statusText(): String =
    when (state) {
        // Here is no heading that says it.
        TaskState.Queued -> stringResource(R.string.status_enqueued)
        is TaskState.WaitingForSpace -> stringResource(R.string.state_waiting_for_space)
        is TaskState.Completed -> stringResource(R.string.status_completed)
        else -> status()
    }

@Composable
private fun TaskProgress(task: Task, progress: () -> Progress?, modifier: Modifier = Modifier) {
    val state = task.state
    val current = progress().takeIf { state.isRunning }
    val stage = current?.text
    val isFailed = state is TaskState.Failed
    val colors = MaterialTheme.colorScheme
    val color = if (isFailed) colors.error else colors.onSurface
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val style = MaterialTheme.typography.titleMedium
            if (isFailed) LineIcon(R.drawable.ic_error, style, color)
            ChangingText(
                text = stage?.let { stringResource(it) } ?: task.statusText(),
                color = color,
                style = style,
            )
        }
        if (state.isRunning) {
            // Words do not wait until somebody has read the last number.
            val numbers = paced(current).takeIf { current != null && stage == null }
            RollingNumber(
                text = numbers?.numbersText().orEmpty(),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                wraps = true,
            )
            DownloadProgress(
                fraction = current?.fraction,
                isRunning = true,
                modifier = Modifier.padding(top = 8.dp),
                isFinishing = current?.isFinishing == true,
            )
        }
    }
}

/** An icon beside the first line of a text, and as high as this line. */
@Composable
private fun LineIcon(@DrawableRes icon: Int, style: TextStyle, tint: Color) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        modifier = Modifier.size(with(LocalDensity.current) { style.lineHeight.toDp() }),
        tint = tint,
    )
}

/** For example "64 %, 3.4 MB/s, 2 min left", or "1:23:45, 1.2 GB" for a recording. */
@Composable
private fun Progress.numbersText(): String =
    listOfNotNull(
            secondsRecorded?.let { lengthText(it) },
            bytesRecorded?.let { sizeText(it) },
            fraction?.let { percentText(it) },
            bytesPerSecond?.let { stringResource(R.string.speed, sizeText(it)) },
            secondsLeft?.let { timeLeftText(it) },
        )
        .joined()

@Composable
private fun TaskAction(task: Task, actions: LogActions, modifier: Modifier) {
    val shapes = SelkieShapes.ButtonInCard
    val state = task.state
    when {
        state is TaskState.Completed -> {}
        state is TaskState.Failed && state.error.category.isFinal -> {}
        state is TaskState.Failed -> {
            val retry = stringResource(R.string.retry)
            val icon = R.drawable.ic_refresh
            if (state.error.isWorthRetrying) {
                StrongButton(retry, actions::restart, modifier, icon, shapes = shapes)
            } else {
                QuietButton(retry, actions::restart, modifier, icon, shapes = shapes)
            }
        }
        state is TaskState.Canceled ->
            StrongButton(
                text = stringResource(R.string.resume),
                onClick = actions::restart,
                modifier = modifier,
                icon = R.drawable.ic_download,
                shapes = shapes,
            )
        else -> StopButton(task, actions::cancel, modifier, shapes)
    }
}

/** Otherwise something else has to be done first, or nothing helps. */
private val TaskError.isWorthRetrying: Boolean
    get() = remedy.let { it == Remedy.Retry || it == Remedy.ShowDetails }

/** @param bottom what lies above the end of the list, for example the navigation bar */
@Composable
private fun Log(text: LogText, margin: Dp, bottom: Dp) {
    val list = rememberLazyListState()
    val end = rememberFollowedEnd(list)
    val selection = remember { SelectionState() }
    DisposableEffect(text) {
        end.onChange(text, isReading = selection.selectedTexts.isNotEmpty())
        onDispose {}
    }
    LaunchedEffect(list, end) {
        snapshotFlow { list.layoutInfo.viewportSize }.collect { end.onResize() }
    }
    Box(Modifier.fillMaxSize()) {
        // The programs write in English, whatever language Selkie speaks.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            SelectionContainer(selection, Modifier.countsEveryTap()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().nestedScroll(end),
                    state = list,
                    contentPadding = PaddingValues(start = margin, end = margin, bottom = bottom),
                ) {
                    items(
                        count = text.rows.size,
                        key = { text.first + it },
                        contentType = { LogRowType },
                    ) {
                        LogRow(text.rows[it])
                    }
                    item(contentType = "end") { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
        ToEnd(
            end = end,
            onClick = {
                selection.clear()
                end.goToEnd()
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 16.dp),
        )
    }
}

/** Long lines wrap, nobody wants to scroll in two directions on a phone. */
@Composable
private fun LogRow(text: String) {
    val colors = MaterialTheme.colorScheme
    when (remember(text) { kindOf(text) }) {
        LogKind.Error -> MarkedRow(text, R.drawable.ic_error, colors.errorContainer)
        LogKind.Warning -> MarkedRow(text, R.drawable.ic_warning, colors.tertiaryContainer)
        LogKind.Other ->
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = logStyle(),
            )
    }
}

/** Easy to find, also for somebody who sees no difference between the colors. */
@Composable
private fun MarkedRow(text: String, @DrawableRes icon: Int, container: Color) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        shape = SelkieShapes.Option,
        color = container,
    ) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineIcon(icon, logStyle(), LocalContentColor.current)
            Text(text, style = logStyle())
        }
    }
}

@Composable private fun logStyle(): TextStyle = MaterialTheme.typography.bodySmall.codeBlock()

private const val LogRowType = "row"

@Composable
private fun ToEnd(end: FollowedEnd, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isVisible by remember(end) { derivedStateOf { end.isAway } }
    val motion = curves
    AnimatedVisibility(
        visible = isVisible,
        modifier = modifier,
        enter = fadeIn(motion.defaultEffectsSpec()),
        exit = fadeOut(motion.fastEffectsSpec()),
    ) {
        QuietButton(
            text = stringResource(R.string.log_to_end),
            onClick = onClick,
            icon = R.drawable.ic_keyboard_arrow_down,
        )
    }
}

/** Until a download stops, its log is only in memory, and closing the app is the end of it. */
private val Task?.hasLostLog: Boolean
    get() =
        when (val state = this?.state) {
            null,
            is TaskState.Completed -> true
            is TaskState.Canceled -> state.isInterrupted
            else -> false
        }

/** @param isGone whether there was a log, otherwise it can still begin */
@Composable
private fun NoLog(isGone: Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (isGone) {
            EmptyState(
                icon = R.drawable.ic_article,
                text = stringResource(R.string.log_gone_desc),
                title = stringResource(R.string.log_gone),
            )
        } else {
            EmptyState(R.drawable.ic_article, stringResource(R.string.log_not_begun))
        }
    }
}

/** From here on the button has enough space beside the state. */
private val SideBySide = 520.dp
