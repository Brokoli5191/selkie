package app.brokoli5191.selkie.ui.details

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.service.label
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.PairedAction
import app.brokoli5191.selkie.ui.component.copyToClipboard
import app.brokoli5191.selkie.ui.component.countsEveryTap
import app.brokoli5191.selkie.ui.text.advice
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.codeBlock
import app.brokoli5191.selkie.ui.theme.inset

/**
 * Says why a link could not be looked up and offers what helps. What the program has written stays
 * one tap away.
 *
 * @param details everything that the program has written
 * @param isNewest whether this has happened with the newest version there is
 * @param onFix gets everything except [Remedy.ShowDetails]. Null if the main button of the screen
 *   does what helps, and then this only explains.
 * @param missingConnection what the phone lacks for a connection, or null if it has one. The
 *   website is not to blame for that, and the download can wait.
 */
@Composable
fun ErrorNotice(
    error: TaskError,
    details: String,
    isNewest: Boolean,
    onFix: ((Remedy) -> Unit)?,
    modifier: Modifier = Modifier,
    missingConnection: TaskState.Reason? = null,
) {
    var showsMessage by rememberSaveable { mutableStateOf(false) }
    val remedy = error.remedy.takeIf { onFix != null }
    val isUnknown = remedy == Remedy.ShowDetails
    val isOffline = missingConnection != null
    val (title, icon) =
        when (missingConnection) {
            null -> error.title to error.icon
            // The Wi-Fi is there, everybody can see that in the status bar.
            TaskState.Reason.WifiLogin -> R.string.state_wifi_login to R.drawable.ic_wifi
            else -> R.string.offline to R.drawable.ic_wifi_off
        }
    Notice(
        text = if (isOffline) stringResource(R.string.offline_desc) else error.advice(isNewest),
        icon = icon,
        modifier = modifier,
        title = stringResource(title),
        kind = if (isOffline) NoticeKind.Hint else error.kind,
        action = remedy?.let { stringResource(it.label) },
        onAction = { if (isUnknown) showsMessage = true else remedy?.let { onFix?.invoke(it) } },
        // If nobody knows what is wrong, it can only be tried once more.
        quietAction = stringResource(if (isUnknown) R.string.retry else R.string.details),
        onQuietAction = { if (isUnknown) onFix?.invoke(Remedy.Retry) else showsMessage = true },
    )
    if (showsMessage) MessageDialog(details, onDismiss = { showsMessage = false })
}

@get:DrawableRes
internal val TaskError.icon: Int
    get() =
        when (category) {
            ErrorCategory.ComponentMissing -> R.drawable.ic_image
            ErrorCategory.AlreadyInArchive,
            ErrorCategory.AlreadySaved -> R.drawable.ic_check

            else -> R.drawable.ic_error
        }

internal val TaskError.kind: NoticeKind
    get() =
        when (category) {
            // Nothing is wrong. Nobody has needed the program before, or it is all there already.
            ErrorCategory.ComponentMissing,
            ErrorCategory.AlreadyInArchive,
            ErrorCategory.AlreadySaved -> NoticeKind.Hint

            else -> NoticeKind.Problem
        }

/** The words of the program itself, for whoever wants to look them up or pass them on. */
@Composable
fun MessageDialog(message: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    CardDialog(
        title = stringResource(R.string.details),
        onDismiss = onDismiss,
        confirm =
            PairedAction(
                text = stringResource(R.string.copy),
                onClick = {
                    if (!context.copyToClipboard(message)) {
                        Toast.makeText(context, R.string.info_copied, Toast.LENGTH_SHORT).show()
                    }
                    onDismiss()
                },
            ),
        leave = stringResource(R.string.close),
    ) {
        Surface(shape = SelkieShapes.Field, color = MaterialTheme.colorScheme.inset) {
            SelectionContainer(Modifier.countsEveryTap().verticalScroll(rememberScrollState())) {
                Text(
                    text = message,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall.codeBlock(),
                )
            }
        }
    }
}

@get:DrawableRes
val Remedy.icon: Int
    get() =
        when (this) {
            Remedy.SignIn -> R.drawable.ic_login
            Remedy.UpdateAndRetry -> R.drawable.ic_system_update_alt
            Remedy.ChooseFormat -> R.drawable.ic_tune
            Remedy.ChooseVideos -> R.drawable.ic_playlist_play
            Remedy.Retry -> R.drawable.ic_refresh
            Remedy.AllowLocalNetwork -> R.drawable.ic_check
            Remedy.ChangeProxy -> R.drawable.ic_alt_route
            Remedy.FreeSpace -> R.drawable.ic_hard_drive
            Remedy.ChooseFolder -> R.drawable.ic_folder
            Remedy.InstallComponent -> R.drawable.ic_download
            Remedy.DownloadSelkie -> R.drawable.ic_open_in_new
            Remedy.DownloadAnyway -> R.drawable.ic_download
            Remedy.ShowDetails -> R.drawable.ic_article
        }
