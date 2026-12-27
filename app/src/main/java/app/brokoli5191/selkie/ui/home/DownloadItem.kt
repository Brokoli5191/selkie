package app.brokoli5191.selkie.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.service.label
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.service.updateText
import app.brokoli5191.selkie.ui.component.DownloadProgress
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.InlineButton
import app.brokoli5191.selkie.ui.component.MediaPreview
import app.brokoli5191.selkie.ui.component.MediaRow
import app.brokoli5191.selkie.ui.component.MediaTitle
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.PictureGap
import app.brokoli5191.selkie.ui.component.SmallPicture
import app.brokoli5191.selkie.ui.component.animatedShape
import app.brokoli5191.selkie.ui.component.picture
import app.brokoli5191.selkie.ui.component.smallPictureWidth
import app.brokoli5191.selkie.ui.details.icon
import app.brokoli5191.selkie.ui.details.kind
import app.brokoli5191.selkie.ui.text.percentText
import app.brokoli5191.selkie.ui.text.sizeText
import app.brokoli5191.selkie.ui.text.status
import app.brokoli5191.selkie.ui.text.summary
import app.brokoli5191.selkie.ui.text.timeText
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.SelkieShape
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.counting

/** What a tap on a download in the list does. */
interface DownloadActions {
    /** Opens the file if there is one, otherwise the same as [showDetails]. */
    fun open(item: HomeItem)

    fun showDetails(item: HomeItem)

    fun cancel(task: Task)

    fun restart(task: Task)

    fun allowMobileData(task: Task)

    /** Does what helps against the error of [task]. */
    fun fix(task: Task, remedy: Remedy)
}

/** How much space a download gets. */
enum class ItemForm {
    Row,
    /** With the progress below it. */
    Card,
    /** The only one that is running, with a picture as wide as the card. */
    LargeCard,
}

/**
 * One download in the list. It stays the same thing while it waits, runs and is done, so its
 * picture and its corners move from one form to the next.
 */
@Composable
internal fun DownloadItem(
    item: HomeItem,
    form: ItemForm,
    corners: SelkieShape,
    isFileGone: Boolean,
    progress: () -> Progress?,
    actions: DownloadActions,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val motion = MaterialTheme.motionScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = animatedShape(if (isPressed) SelkieShapes.CardPressed else corners),
        color = MaterialTheme.colorScheme.card,
    ) {
        SharedTransitionLayout(
            Modifier.combinedClickable(
                interactionSource = interactions,
                indication = ripple(),
                onLongClickLabel = stringResource(R.string.details),
                onLongClick = { actions.showDetails(item) },
                onClick = { actions.open(item) },
            ),
        ) {
            AnimatedContent(
                // What disappears keeps what it has shown until then.
                targetState = Shown(item, form, isFileGone),
                transitionSpec = {
                    fadeIn(motion.defaultEffectsSpec())
                        .togetherWith(fadeOut(motion.fastEffectsSpec()))
                        .using(SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() })
                },
                contentKey = { it.form },
            ) { shown ->
                val picture =
                    Modifier.movingPicture(
                        transition = this@SharedTransitionLayout,
                        visibility = this,
                        shape =
                            if (shown.form == ItemForm.LargeCard) LargePicture else SmallPicture,
                    )
                val task = (shown.item as? HomeItem.InQueue)?.task
                if (shown.form == ItemForm.Row || task == null) {
                    RestingDownload(shown.item, shown.isFileGone, actions, picture)
                } else {
                    RunningDownload(
                        task = task,
                        isLarge = shown.form == ItemForm.LargeCard,
                        progress = progress,
                        onCancel = { actions.cancel(task) },
                        picture = picture,
                    )
                }
            }
        }
    }
}

private data class Shown(val item: HomeItem, val form: ItemForm, val isFileGone: Boolean)

@Composable
private fun Modifier.movingPicture(
    transition: SharedTransitionScope,
    visibility: AnimatedVisibilityScope,
    shape: SelkieShape,
): Modifier {
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.geometry.Rect>()
    return with(transition) {
        sharedElement(
            sharedContentState = rememberSharedContentState("picture"),
            animatedVisibilityScope = visibility,
            boundsTransform = { _, _ -> spring },
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

/** Something that waits, that has stopped or that is done. */
@Composable
private fun RestingDownload(
    item: HomeItem,
    isFileGone: Boolean,
    actions: DownloadActions,
    picture: Modifier,
) {
    MediaRow(
        title = item.title,
        picture = item.picture,
        type = item.types.firstOrNull(),
        trailing = { ItemAction(item, actions) },
        pictureModifier = picture,
    ) {
        Status(item, isFileGone)
        if (item is HomeItem.InQueue) Suggestion(item.task, actions)
    }
}

/** What helps if a download cannot go on by itself and trying again is not enough. */
@Composable
private fun Suggestion(task: Task, actions: DownloadActions) {
    val remedy = task.remedy
    val waiting = task.state as? TaskState.WaitingForNetwork
    val (label, action) =
        when {
            waiting?.reason == TaskState.Reason.MobileData ->
                R.string.use_mobile_data to { actions.allowMobileData(task) }

            remedy == null || remedy == Remedy.Retry || remedy == Remedy.ShowDetails -> return
            // They say what will be installed, and how large it is.
            remedy == Remedy.InstallComponent ->
                remedy.label to { actions.showDetails(HomeItem.InQueue(task)) }

            else -> remedy.label to { actions.fix(task, remedy) }
        }
    InlineButton(stringResource(label), action)
}

@Composable
private fun Status(item: HomeItem, isFileGone: Boolean) {
    val error = ((item as? HomeItem.InQueue)?.task?.state as? TaskState.Failed)?.error
    val colors = MaterialTheme.colorScheme
    val color = if (error?.kind == NoticeKind.Problem) colors.error else colors.onSurfaceVariant
    Row(Modifier.padding(top = 2.dp)) {
        if (error != null) {
            Icon(
                painterResource(error.icon),
                contentDescription = null,
                modifier = Modifier.padding(top = 1.dp, end = 6.dp).size(18.dp),
                tint = color,
            )
        }
        Text(
            text =
                when {
                    isFileGone -> stringResource(R.string.file_deleted)
                    item is HomeItem.InQueue -> item.task.status()
                    item is HomeItem.InHistory -> item.entry.summary()
                    else -> ""
                },
            color = color,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** The one thing that is most likely wanted next. Everything else is among the details. */
@Composable
private fun ItemAction(item: HomeItem, actions: DownloadActions) {
    val task = (item as? HomeItem.InQueue)?.task
    val state = task?.state
    when {
        task?.wantsRetry == true ->
            IconAction(
                R.drawable.ic_refresh,
                stringResource(R.string.retry),
                { actions.restart(task) },
            )

        state is TaskState.Canceled ->
            IconAction(
                R.drawable.ic_download,
                stringResource(R.string.resume),
                { actions.restart(task) },
            )

        state?.isActive == true ->
            IconAction(
                R.drawable.ic_close,
                stringResource(R.string.cancel),
                { actions.cancel(task) },
            )

        else ->
            IconAction(
                R.drawable.ic_more_vert,
                stringResource(R.string.more_about, item.title),
                { actions.showDetails(item) },
            )
    }
}

/** Whether the next step is another attempt, at once or after something was done elsewhere. */
private val Task.wantsRetry: Boolean
    get() =
        when (remedy) {
            Remedy.Retry,
            Remedy.FreeSpace,
            Remedy.ChooseFolder,
            Remedy.ShowDetails -> true

            else -> false
        }

@Composable
private fun RunningDownload(
    task: Task,
    isLarge: Boolean,
    progress: () -> Progress?,
    onCancel: () -> Unit,
    picture: Modifier,
) {
    val item = HomeItem.InQueue(task)
    Column {
        if (isLarge) {
            ItemPicture(
                item = item,
                shape = LargePicture,
                modifier = Modifier.padding(CardGap).then(picture).fillMaxWidth().aspectRatio(2.1f),
            )
        }
        Column(
            if (isLarge) Modifier.padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp)
            else Modifier.padding(PictureGap),
        ) {
            Row {
                if (!isLarge) {
                    ItemPicture(
                        item = item,
                        shape = SmallPicture,
                        modifier =
                            Modifier.padding(end = 14.dp)
                                .then(picture)
                                .width(smallPictureWidth())
                                .aspectRatio(16f / 9),
                    )
                }
                MediaTitle(task.title, Modifier.weight(1f))
                IconAction(
                    icon = R.drawable.ic_close,
                    label = stringResource(R.string.cancel),
                    onClick = onCancel,
                    // The cross lines up with what is below it, not the space around it.
                    modifier = Modifier.offset(x = 12.dp, y = (-12).dp),
                )
            }
            RunningStatus(task.state, isLarge, progress)
        }
    }
}

/** The percentage of a single download is the most important number on the whole screen. */
@Composable
private fun RunningStatus(state: TaskState, isLarge: Boolean, progress: () -> Progress?) {
    val current = remember(state) { LastProgress() }.update(progress())
    val fraction = current?.fraction
    val isProcessing = current?.stage == Progress.Stage.Processing
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        if (fraction != null && !isProcessing) {
            val typography = MaterialTheme.typography
            Text(
                text = percentText(fraction),
                // Of several numbers, none is more important than the others.
                style =
                    if (isLarge) typography.displaySmallEmphasized.counting()
                    else typography.headlineSmall.counting(),
            )
        } else {
            Text(
                text =
                    stringResource(
                        when {
                            isProcessing -> R.string.state_processing
                            state == TaskState.LookingUp -> R.string.status_fetching_video_info
                            state is TaskState.Updating -> updateText(state.error, state.isWaiting)
                            else -> R.string.status_downloading
                        },
                    ),
                modifier = Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Column(
            modifier = Modifier.padding(bottom = 4.dp),
            horizontalAlignment = Alignment.End,
        ) {
            current?.bytesPerSecond?.let { Fact(stringResource(R.string.speed, sizeText(it))) }
            current?.secondsLeft?.let { Fact(stringResource(R.string.time_left, timeText(it))) }
        }
    }
    DownloadProgress(
        fraction = fraction,
        isRunning = true,
        modifier = Modifier.padding(top = 10.dp),
        isFinishing = isProcessing,
    )
}

/** Between two states there can be a moment without any progress, and nothing shall flicker. */
private class LastProgress {
    private var latest: Progress? = null

    fun update(progress: Progress?): Progress? {
        if (progress != null) latest = progress
        return latest
    }
}

@Composable
private fun Fact(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium.counting(),
    )
}

@Composable
private fun ItemPicture(item: HomeItem, shape: SelkieShape, modifier: Modifier) {
    MediaPreview(item.picture, item.types.firstOrNull(), modifier, shape)
}

/** As wide as the card. */
private val LargePicture = SelkieShapes.InCard

val HomeItem.title: String
    get() =
        when (this) {
            is HomeItem.InQueue -> task.title
            is HomeItem.InHistory -> entry.title
        }

private val HomeItem.picture: Any?
    get() =
        when (this) {
            is HomeItem.InQueue -> task.info.thumbnailUrl.ifEmpty { null }
            is HomeItem.InHistory -> entry.picture
        }
