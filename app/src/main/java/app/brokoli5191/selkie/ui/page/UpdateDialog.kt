package app.brokoli5191.selkie.ui.page

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.update.ApkDownload
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.AvailableUpdate
import app.brokoli5191.selkie.util.makeToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun UpdateDialog(update: AvailableUpdate, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Int?>(null) }

    // Coming back from the system settings: the installer itself explains a missing permission.
    val installPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            AppUpdates.install(context)
        }

    UpdateDialogImpl(
        title = "Selkie ${update.version}",
        releaseNote = update.release.body.orEmpty(),
        progress = progress,
        onConfirmUpdate = {
            scope.launch {
                progress = 0
                try {
                    AppUpdates.download(context, update).collect { state ->
                        when (state) {
                            is ApkDownload.Progress -> progress = state.percent
                            is ApkDownload.Finished ->
                                if (context.canInstallPackages()) AppUpdates.install(context)
                                else installPermission.launch(context.installPermissionIntent())
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                    context.makeToast(R.string.app_update_failed)
                } finally {
                    progress = null
                }
            }
        },
        onDismissRequest = onDismissRequest,
    )
}

private fun Context.canInstallPackages() =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()

private fun Context.installPermissionIntent() =
    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri())

@Composable
fun UpdateDialogImpl(
    title: String,
    releaseNote: String,
    progress: Int?,
    onConfirmUpdate: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        icon = { Icon(Icons.Outlined.NewReleases, null) },
        confirmButton = {
            Button(onClick = { if (progress == null) onConfirmUpdate() }) {
                Text(
                    text = progress?.let { "$it %" } ?: stringResource(R.string.update),
                    modifier = Modifier.animateContentSize(),
                )
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismissRequest) {
                Text(text = stringResource(id = R.string.dismiss))
            }
        },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(releaseNote) } },
    )
}

@Preview
@Composable
private fun UpdateDialogPreview() {
    UpdateDialogImpl(
        title = "Selkie 1.0.1",
        releaseNote = "- One line per change",
        progress = 42,
        onConfirmUpdate = {},
        onDismissRequest = {},
    )
}
