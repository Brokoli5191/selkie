package app.brokoli5191.selkie.service

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.brokoli5191.selkie.download.Downloader
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Tells Android that Selkie is busy, so that downloads go on when the user leaves the app or turns
 * off the screen. The work itself is done in [Downloader]. This service starts with the first
 * active task and ends with the last one, also when all that is left are tasks that wait for a
 * network.
 */
class DownloadService : LifecycleService() {
    private val downloader: Downloader by inject()
    private val notifications: DownloadNotifications by inject()
    private var isObserving = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // Android demands this after every start, within a few seconds.
        if (!enterForeground()) {
            stopSelf()
        } else if (!isObserving) {
            isObserving = true
            observe()
        }
        // Without the queue there is nothing to do, and that one starts the service by itself.
        return START_NOT_STICKY
    }

    private fun enterForeground(): Boolean {
        val type =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        val notification = notifications.ongoing(downloader.tasks.value, downloader.progress.value)
        return try {
            ServiceCompat.startForeground(
                this,
                DownloadNotifications.ONGOING_ID,
                notification,
                type,
            )
            true
        } catch (e: IllegalStateException) {
            // Android 12 and later refuse this if the app is in the background. The downloads go on
            // for as long as Android lets the app live.
            Log.w(TAG, "Not allowed to run in the foreground", e)
            false
        }
    }

    private fun observe() {
        lifecycleScope.launch {
            downloader.tasks.collect { tasks -> if (tasks.none { it.state.isActive }) finish() }
        }
        lifecycleScope.launch {
            combine(downloader.tasks, downloader.progress, ::Pair).conflate().collect {
                (tasks, progress) ->
                if (tasks.any { it.state.isActive }) notifications.showOngoing(tasks, progress)
                // Android ignores notifications that change more often.
                delay(1.seconds)
            }
        }
        lifecycleScope.launch {
            val isBusy = downloader.tasks.map { tasks -> tasks.any { it.state.isRunning } }
            DeviceWakeLock(this@DownloadService).holdWhile(isBusy)
        }
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "DownloadService"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, DownloadService::class.java),
                )
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Not allowed to start", e)
            }
        }
    }
}
