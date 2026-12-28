package app.brokoli5191.selkie.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import app.brokoli5191.selkie.QuickDownloadActivity
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.inChosenLanguage

/**
 * The tile in the quick settings. A tap opens the sheet for the links in the clipboard.
 *
 * Android remembers the tile by the name of this class. Under another name it would disappear for
 * everybody who has added it.
 */
class DownloadTileService : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        // Up to version 9, Android shows a new tile as if it were turned on.
        tile.state = Tile.STATE_INACTIVE
        // The label from the manifest is in the language of Android, and Selkie can have another.
        val texts = inChosenLanguage()
        tile.label = texts.getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = texts.getString(R.string.tile_subtitle)
        }
        tile.updateTile()
    }

    override fun onClick() {
        if (isLocked) unlockAndRun(::openSheet) else openSheet()
    }

    private fun openSheet() {
        val intent = QuickDownloadActivity.forClipboard(this)
        TileServiceCompat.startActivityAndCollapse(
            this,
            PendingIntentActivityWrapper(
                this,
                0,
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT,
                /* isMutable = */ false,
            ),
        )
    }
}
