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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.service.advice
import app.brokoli5191.selkie.service.label
import app.brokoli5191.selkie.service.title
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.DialogButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.NoticeKind
import app.brokoli5191.selkie.ui.component.copyToClipboard
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.inset

/**
 * Says why a link could not be looked up and offers what helps. What the program has written stays
 * one tap away.
 *
 * @param details everything that the program has written
 * @param isNewest whether this has happened with the newest version there is
 * @param onFix gets everything except [Remedy.ShowDetails]
 */
@Composable
fun ErrorNotice(
    error: TaskError,
    details: String,
    isNewest: Boolean,
    onFix: (Remedy) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showsMessage by rememberSaveable { mutableStateOf(false) }
    val remedy = error.remedy?.forLookup
    val isUnknown = remedy == Remedy.ShowDetails
    Notice(
        text = stringResource(error.advice(isNewest)),
        icon = error.icon,
        modifier = modifier,
        title = stringResource(error.title),
        kind = error.kind,
        action = remedy?.let { stringResource(it.label) },
        onAction = { if (isUnknown) showsMessage = true else remedy?.let(onFix) },
        // If nobody knows what is wrong, it can only be tried once more.
        quietAction = stringResource(if (isUnknown) R.string.retry else R.string.details),
        onQuietAction = { if (isUnknown) onFix(Remedy.Retry) else showsMessage = true },
    )
    if (showsMessage) MessageDialog(details, onDismiss = { showsMessage = false })
}

/** Nothing is chosen and nothing is saved yet. Trying again is all that is left. */
private val Remedy.forLookup: Remedy
    get() =
        when (this) {
            Remedy.ChooseFormat,
            Remedy.ChooseVideos,
            Remedy.ChooseFolder,
            Remedy.DownloadAnyway -> Remedy.Retry

            else -> this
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
        confirm = {
            DialogButton(
                text = stringResource(R.string.copy),
                onClick = {
                    if (!context.copyToClipboard(message)) {
                        Toast.makeText(context, R.string.info_copied, Toast.LENGTH_SHORT).show()
                    }
                    onDismiss()
                },
            )
        },
        leave = stringResource(R.string.close),
    ) {
        Surface(shape = SelkieShapes.Field, color = MaterialTheme.colorScheme.inset) {
            SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = message,
                    modifier = Modifier.padding(16.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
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
            Remedy.FreeSpace -> R.drawable.ic_hard_drive
            Remedy.ChooseFolder -> R.drawable.ic_folder
            Remedy.InstallComponent -> R.drawable.ic_download
            Remedy.DownloadAnyway -> R.drawable.ic_download
            Remedy.ShowDetails -> R.drawable.ic_article
        }
