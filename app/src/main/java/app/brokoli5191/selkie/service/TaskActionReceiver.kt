package app.brokoli5191.selkie.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.Downloader
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Does what the buttons in the notifications promise. */
class TaskActionReceiver : BroadcastReceiver(), KoinComponent {
    private val downloader: Downloader by inject()
    private val notifications: DownloadNotifications by inject()

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_CANCEL_ALL -> downloader.cancelAll()
            ACTION_USE_MOBILE_DATA -> downloader.allowForAll(Consent.MobileData)
            ACTION_USE_METERED_WIFI -> downloader.allowForAll(Consent.MeteredWifi)
            ACTION_RESUME -> {
                notifications.hideInterrupted()
                val ids = intent.getStringArrayExtra(TASK_IDS)
                if (ids == null) downloader.restartInterrupted()
                else downloader.restartAll(ids.toSet())
            }
        }
        val taskId = intent.data?.schemeSpecificPart ?: return
        when (intent.action) {
            ACTION_CANCEL -> downloader.cancel(taskId)
            ACTION_RETRY -> {
                notifications.hideResults(listOf(taskId))
                downloader.restart(taskId)
            }

            ACTION_UPDATE -> {
                notifications.hideResults(listOf(taskId))
                downloader.updateAndRestart(taskId)
            }
        }
    }

    companion object {
        const val ACTION_CANCEL = "app.brokoli5191.selkie.action.CANCEL"
        const val ACTION_CANCEL_ALL = "app.brokoli5191.selkie.action.CANCEL_ALL"
        const val ACTION_USE_MOBILE_DATA = "app.brokoli5191.selkie.action.USE_MOBILE_DATA"
        const val ACTION_USE_METERED_WIFI = "app.brokoli5191.selkie.action.USE_METERED_WIFI"
        const val ACTION_RESUME = "app.brokoli5191.selkie.action.RESUME"
        const val ACTION_RETRY = "app.brokoli5191.selkie.action.RETRY"
        const val ACTION_UPDATE = "app.brokoli5191.selkie.action.UPDATE"

        /**
         * Which downloads [ACTION_RESUME] is about. Others may have stopped long before. If it is
         * missing, there were too many, and then it is about all that were interrupted.
         */
        const val TASK_IDS = "task_ids"
    }
}
