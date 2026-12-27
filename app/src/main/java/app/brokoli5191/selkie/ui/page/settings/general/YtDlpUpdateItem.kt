package app.brokoli5191.selkie.ui.page.settings.general

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.settings.YtDlpUpdates
import app.brokoli5191.selkie.ui.component.PreferenceItem
import app.brokoli5191.selkie.util.makeToast
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Shows the version of yt-dlp and updates it on a tap. */
@Composable
fun YtDlpUpdateItem(
    installed: InstalledYtDlp = koinInject(),
    updates: YtDlpUpdates = koinInject(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by installed.version.collectAsStateWithLifecycle()
    var isUpdating by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    fun update() {
        scope.launch {
            isUpdating = true
            try {
                updates.update()
                val message = context.getString(R.string.yt_dlp_up_to_date)
                context.makeToast("$message (${installed.version.value})")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                context.makeToast(R.string.yt_dlp_update_fail)
            }
            isUpdating = false
        }
    }

    PreferenceItem(
        title = stringResource(R.string.ytdlp_update_action),
        description = version.ifEmpty { stringResource(R.string.ytdlp_update) },
        leadingIcon = {
            val modifier = Modifier.padding(start = 8.dp, end = 16.dp).size(24.dp)
            if (isUpdating) {
                CircularProgressIndicator(modifier = modifier.padding(2.dp))
            } else {
                Icon(
                    imageVector = Icons.Outlined.Update,
                    contentDescription = null,
                    modifier = modifier,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        onClick = { if (!isUpdating) update() },
        onClickLabel = stringResource(R.string.update),
        trailingIcon = {
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.open_settings),
                )
            }
        },
    )
    if (showSettings) YtdlpUpdateChannelDialog(onDismissRequest = { showSettings = false })
}
