package app.brokoli5191.selkie.ui.page.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.service.message
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.service.toSizeText
import app.brokoli5191.selkie.ui.common.AsyncImageImpl
import java.text.NumberFormat

@Composable
fun TaskItem(task: Task, progress: Progress?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (task.info.thumbnailUrl.isNotEmpty()) {
            AsyncImageImpl(
                model = task.info.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(112.dp).aspectRatio(16f / 9f),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (task.info.uploader.isNotEmpty()) {
                Text(
                    text = task.info.uploader,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = task.state.describe(progress),
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (task.state is TaskState.Failed) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (task.state.isRunning) {
                val fraction = progress?.fraction
                if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator({ fraction }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun TaskState.describe(progress: Progress?): String =
    when (this) {
        TaskState.Queued -> stringResource(R.string.status_enqueued)
        TaskState.LookingUp -> stringResource(R.string.status_fetching_video_info)
        TaskState.Downloading -> progress.describe()
        is TaskState.WaitingForNetwork ->
            stringResource(
                when (reason) {
                    TaskState.Reason.Offline -> R.string.state_waiting_for_network
                    TaskState.Reason.MobileData -> R.string.state_waiting_for_wifi
                },
            )

        is TaskState.Canceled ->
            stringResource(
                if (isInterrupted) R.string.state_interrupted else R.string.status_canceled,
            )

        is TaskState.Failed -> stringResource(error.step.message)
        is TaskState.Completed -> stringResource(R.string.status_completed)
    }

@Composable
private fun Progress?.describe(): String {
    if (this?.stage == Progress.Stage.Processing) return stringResource(R.string.state_processing)
    val percent = this?.fraction?.let { NumberFormat.getPercentInstance().format(it) }
    val speed =
        this?.bytesPerSecond?.let {
            stringResource(R.string.speed, it.toSizeText(LocalContext.current))
        }
    return listOfNotNull(stringResource(R.string.status_downloading), percent, speed)
        .joinToString(" · ")
}
