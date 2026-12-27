package app.brokoli5191.selkie.ui.page.download

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.ui.component.ActionSheetItem

/** What the user can do with a task. */
sealed interface TaskAction {
    /** False if the user probably wants to do something else with the task afterwards. */
    val closesSheet: Boolean
        get() = true

    data object Cancel : TaskAction

    data object Restart : TaskAction

    data object UseMobileData : TaskAction

    data object Remove : TaskAction

    data class OpenFile(val file: String) : TaskAction

    data class ShareFile(val file: String) : TaskAction

    data class OpenLink(val link: String) : TaskAction

    data object CopyLink : TaskAction {
        override val closesSheet = false
    }

    data class CopyError(val error: TaskError) : TaskAction {
        override val closesSheet = false
    }
}

@Composable
fun TaskActions(task: Task, onAction: (TaskAction) -> Unit) {
    val state = task.state
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
            text = task.title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        if (state is TaskState.Failed) {
            SelectionContainer {
                Text(
                    text = state.error.message,
                    style =
                        MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }

        if (state is TaskState.Completed) {
            for (file in state.files.take(1)) {
                Item(Icons.Outlined.PlayArrow, R.string.open_file) {
                    onAction(TaskAction.OpenFile(file))
                }
                Item(Icons.Outlined.Share, R.string.share) { onAction(TaskAction.ShareFile(file)) }
            }
        }
        if (state.isStopped) {
            Item(Icons.Outlined.RestartAlt, R.string.resume) { onAction(TaskAction.Restart) }
        }
        if (state is TaskState.Failed) {
            Item(Icons.Outlined.ErrorOutline, R.string.copy_error_report) {
                onAction(TaskAction.CopyError(state.error))
            }
        }
        if (state == TaskState.WaitingForNetwork(TaskState.Reason.MobileData)) {
            Item(Icons.Outlined.SignalCellularAlt, R.string.use_mobile_data) {
                onAction(TaskAction.UseMobileData)
            }
        }
        if (state.isActive) {
            Item(Icons.Outlined.Cancel, R.string.cancel) { onAction(TaskAction.Cancel) }
        }
        Item(Icons.Outlined.ContentCopy, R.string.copy_link) { onAction(TaskAction.CopyLink) }
        Item(Icons.AutoMirrored.Outlined.OpenInNew, R.string.open_url) {
            onAction(TaskAction.OpenLink(task.info.webpageUrl.ifEmpty { task.url }))
        }
        if (task.info.thumbnailUrl.isNotEmpty()) {
            Item(Icons.Outlined.Image, R.string.thumbnail) {
                onAction(TaskAction.OpenLink(task.info.thumbnailUrl))
            }
        }
        if (!state.isActive) {
            Item(Icons.Outlined.Delete, R.string.delete) { onAction(TaskAction.Remove) }
        }
    }
}

@Composable
private fun Item(icon: ImageVector, label: Int, onClick: () -> Unit) {
    ActionSheetItem(
        leadingIcon = { Icon(icon, contentDescription = null) },
        text = { Text(stringResource(label)) },
        onClick = onClick,
    )
}
