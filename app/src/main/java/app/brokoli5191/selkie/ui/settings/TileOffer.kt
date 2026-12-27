package app.brokoli5191.selkie.ui.settings

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.service.DownloadTileService

/**
 * Lets Android ask whether the tile shall go into the quick settings.
 *
 * @param say tells what has become of it
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun Context.offerTile(say: (Int) -> Unit) {
    val statusBar = getSystemService<StatusBarManager>() ?: return say(R.string.tile_failed)
    statusBar.requestAddTileService(
        ComponentName(this, DownloadTileService::class.java),
        getString(R.string.tile_label),
        Icon.createWithResource(this, R.drawable.ic_download),
        mainExecutor,
    ) { result ->
        tileOutcome(result)?.let(say)
    }
}

/** What to say about an answer of Android, or null if there is no reason to say anything. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@StringRes
internal fun tileOutcome(result: Int): Int? =
    when (result) {
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.tile_added
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.tile_exists
        // After three refusals, Android says this at once and does not ask any more. It does not
        // even look whether somebody has added the tile by hand since then.
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> R.string.tile_not_added
        // After a second tap, while the question comes up.
        StatusBarManager.TILE_ADD_REQUEST_ERROR_REQUEST_IN_PROGRESS -> null
        else -> R.string.tile_failed
    }
