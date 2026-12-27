package app.brokoli5191.selkie.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.brokoli5191.selkie.download.Downloader
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Does what the buttons in the notifications promise. */
class TaskActionReceiver : BroadcastReceiver(), KoinComponent {
    private val downloader: Downloader by inject()
    private val notifications: DownloadNotifications by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CANCEL_ALL) downloader.cancelAll()
        val taskId = intent.data?.schemeSpecificPart ?: return
        when (intent.action) {
            ACTION_CANCEL -> downloader.cancel(taskId)
            ACTION_RETRY -> {
                notifications.hideResult(taskId)
                downloader.restart(taskId)
            }

            ACTION_UPDATE -> {
                notifications.hideResult(taskId)
                downloader.updateAndRestart(taskId)
            }
        }
    }

    companion object {
        const val ACTION_CANCEL = "app.brokoli5191.selkie.action.CANCEL"
        const val ACTION_CANCEL_ALL = "app.brokoli5191.selkie.action.CANCEL_ALL"
        const val ACTION_RETRY = "app.brokoli5191.selkie.action.RETRY"
        const val ACTION_UPDATE = "app.brokoli5191.selkie.action.UPDATE"
    }
}
