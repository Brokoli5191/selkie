package app.brokoli5191.selkie.ui.component

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Task

/**
 * Ends a download. Of a live stream there is something by then, and it does not get lost. While
 * that is being saved, there is nothing more to stop.
 */
@Composable
fun StopButton(
    task: Task,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shapes: ButtonShapes = ButtonDefaults.shapes(),
) {
    val text = if (task.isLive) R.string.stop_recording else R.string.cancel_download
    QuietButton(stringResource(text), onClick, modifier, task.stopIcon, !task.isStopped, shapes)
}

/** The same for a row, where there is no space for words. */
@Composable
fun StopAction(task: Task, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val text = if (task.isLive) R.string.stop_recording else R.string.cancel
    IconAction(task.stopIcon, stringResource(text), onClick, modifier, !task.isStopped)
}

private val Task.isLive: Boolean
    get() = recording != null

private val Task.isStopped: Boolean
    get() = recording == Task.Recording.Stopped

private val Task.stopIcon: Int
    get() = if (isLive) R.drawable.ic_stop else R.drawable.ic_close
