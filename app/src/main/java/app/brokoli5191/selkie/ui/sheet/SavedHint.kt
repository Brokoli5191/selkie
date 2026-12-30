package app.brokoli5191.selkie.ui.sheet

import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.Arrival
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.RowGroup
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.rememberOtherApps

/**
 * Says that an earlier download is still there. Whoever wants another one takes the main button,
 * which says so then.
 *
 * @param file from the earlier download, or null if there is none
 */
@Composable
internal fun SavedHint(file: String?, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    Arrival(file) { saved ->
        RowGroup(modifier) {
            row {
                ActionRow(
                    title = stringResource(R.string.already_saved),
                    onClick = { onOpen(saved) },
                    icon = R.drawable.ic_check,
                    trailing = {
                        Text(
                            text = stringResource(R.string.open),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    },
                )
            }
        }
    }
}

/** Says that Selkie is downloading the same already, in the same place as [SavedHint]. */
@Composable
internal fun UnderWayHint(isHere: Boolean, modifier: Modifier = Modifier) {
    Arrival(isHere) {
        RowGroup(modifier) {
            row {
                TextRow(
                    title = stringResource(R.string.already_under_way),
                    text = null,
                    icon = R.drawable.ic_download,
                )
            }
        }
    }
}

/**
 * Opens files in another app. As soon as that covers the sheet, nobody needs it any more.
 *
 * @param messages what to say if that does not work, for [SheetMessage]
 */
@Composable
internal fun rememberFileOpener(
    messages: SnackbarHostState,
    leave: () -> Unit,
): (String) -> Unit {
    val apps = rememberOtherApps(messages)
    val leaveNow by rememberUpdatedState(leave)
    var isOpening by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isOpening = false }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (isOpening) leaveNow() }

    val message = messages.currentSnackbarData
    LaunchedEffect(message) { if (message != null) isOpening = false }
    return remember(apps) {
        { file ->
            isOpening = true
            apps.open(listOf(file))
        }
    }
}

/** Says what a snackbar says elsewhere. The sheet would hide that. */
@Composable
internal fun SheetMessage(messages: SnackbarHostState) {
    val message = messages.currentSnackbarData ?: return
    val text = message.visuals.message
    val action = message.visuals.actionLabel
    if (action == null) {
        val context = LocalContext.current
        LaunchedEffect(message) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            message.dismiss()
        }
    } else {
        // That is all that somebody can do about a file that does not open.
        CardDialog(
            title = stringResource(R.string.folder_allow_all_files),
            onDismiss = message::dismiss,
            confirm = PairedAction(action, onClick = message::performAction),
        ) {
            Text(text, Modifier.verticalScroll(rememberScrollState()))
        }
    }
}
