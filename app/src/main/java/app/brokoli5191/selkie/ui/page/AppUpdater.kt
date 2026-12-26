package app.brokoli5191.selkie.ui.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.brokoli5191.selkie.update.AppUpdates
import app.brokoli5191.selkie.update.AvailableUpdate
import app.brokoli5191.selkie.util.PreferenceUtil

/** Looks for a new version once per start and offers it. */
@Composable
fun AppUpdater() {
    var update by remember { mutableStateOf<AvailableUpdate?>(null) }

    LaunchedEffect(Unit) {
        if (!PreferenceUtil.isAutoUpdateEnabled()) return@LaunchedEffect
        if (!PreferenceUtil.isNetworkAvailableForDownload()) return@LaunchedEffect
        runCatching { AppUpdates.check() }
            .onSuccess { update = it }
            .onFailure { it.printStackTrace() }
    }

    update?.let { UpdateDialog(update = it, onDismissRequest = { update = null }) }
}
