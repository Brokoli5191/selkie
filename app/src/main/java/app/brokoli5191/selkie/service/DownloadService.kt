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
import app.brokoli5191.selkie.util.isInView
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
    private var lastStartId = 0
    private var isObserving = false

    private val hasActiveTasks: Boolean
        get() = downloader.tasks.value.any { it.state.isActive }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        // Android demands this after every start, within a few seconds.
        if (!enterForeground()) {
            stopSelfResult(startId)
        } else {
            if (!isObserving) observe()
            isObserving = true
            lifecycleScope.launch {
                downloader.awaitTasks()
                if (!hasActiveTasks) finish()
            }
        }
        // Without the queue there is nothing to do, and that one starts the service by itself.
        return START_NOT_STICKY
    }

    /**
     * The downloads go on without a window. But some phones end the app at this moment, and whoever
     * has done that does not need to hear it. Otherwise [InterruptionWatch] soon looks after them
     * again.
     */
    override fun onTaskRemoved(rootIntent: Intent?) = InterruptionService.cancel(this)

    override fun onDestroy() {
        super.onDestroy()
        // A download that came just when the last one ended did not cause a start of its own.
        if (isObserving && hasActiveTasks) start(applicationContext)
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
            downloader.awaitTasks()
            downloader.tasks.collect { if (!hasActiveTasks) finish() }
        }
        lifecycleScope.launch {
            combine(downloader.tasks, downloader.progress, notifications.language) { _, _, _ -> }
                .conflate()
                .collect {
                    if (hasActiveTasks) {
                        notifications.showOngoing(downloader.tasks.value, downloader.progress.value)
                    }
                    // Android ignores notifications that change more often.
                    delay(1.seconds)
                }
        }
        lifecycleScope.launch {
            val isBusy = downloader.tasks.map { tasks -> tasks.any { it.state.keepsAwake } }
            DeviceWakeLock(this@DownloadService).holdWhile(isBusy)
        }
    }

    private fun finish() {
        // Another start can be on its way. Android would take it for a broken promise if the
        // service
        // ended without entering the foreground for that one too.
        if (stopSelfResult(lastStartId)) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    companion object {
        private const val TAG = "DownloadService"

        /**
         * In the background, Android only lets a service start that promises to be in the
         * foreground within seconds, and ends the app if it is late. A slow phone can be busy with
         * a page of Selkie for that long. But as long as somebody looks at it, there is no need for
         * a promise.
         *
         * @return false if Android does not allow it, because the app is in the background
         */
        fun start(context: Context): Boolean =
            try {
                val intent = Intent(context, DownloadService::class.java)
                if (isInView()) context.startService(intent)
                else ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Not allowed to start", e)
                false
            }
    }
}
