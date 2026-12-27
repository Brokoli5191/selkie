package app.brokoli5191.selkie.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import app.brokoli5191.selkie.MainActivity
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.util.FileUtil
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * What Selkie shows in the notification area: one notification for everything that is going on, and
 * one for each task that has ended.
 *
 * @param areResultsWanted the setting. The first notification belongs to the service and stays.
 */
class DownloadNotifications(
    private val context: Context,
    private val areResultsWanted: () -> Boolean,
) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                channel(RUNNING, R.string.channel_running),
                channel(RESULTS, R.string.channel_results),
            ),
        )
    }

    // Low means without a sound. Nobody wants to hear one for each video of a playlist.
    private fun channel(id: String, name: Int) =
        NotificationChannelCompat.Builder(id, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(name))
            .build()

    fun showOngoing(tasks: List<Task>, progress: Map<String, Progress>) =
        show(ONGOING_ID, null, ongoing(tasks, progress))

    fun ongoing(tasks: List<Task>, progress: Map<String, Progress>): Notification {
        val running = tasks.filter { it.state.isRunning }
        val single = running.singleOrNull()
        val fraction = running.averageOf { progress[it.id]?.fraction }
        val builder =
            NotificationCompat.Builder(context, RUNNING)
                .setSmallIcon(R.drawable.ic_stat_selkie)
                .setContentTitle(titleFor(tasks, running))
                .setContentText(running.joinToString { it.title })
                .setContentIntent(openApp())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                // Android 16 and later can show this in the status bar and on the lock screen.
                .setRequestPromotedOngoing(running.isNotEmpty())
        if (running.isNotEmpty()) {
            builder.setProgress(100, fraction.toPercent(), fraction == null)
            fraction?.let { builder.setShortCriticalText(percentFormat.format(it)) }
        }
        if (single != null) {
            builder.setContentText(progress[single.id].describe())
            builder.addAction(0, context.getString(R.string.cancel), cancel(single))
        }
        return builder.build()
    }

    private fun titleFor(tasks: List<Task>, running: List<Task>): String {
        val waiting = tasks.map { it.state }.filterIsInstance<TaskState.WaitingForNetwork>()
        return when {
            running.size == 1 -> running.single().title
            running.isNotEmpty() ->
                context.resources.getQuantityString(
                    R.plurals.downloads_running,
                    running.size,
                    running.size,
                )

            waiting.any { it.reason == TaskState.Reason.Offline } ->
                context.getString(R.string.state_waiting_for_network)

            waiting.isNotEmpty() -> context.getString(R.string.state_waiting_for_wifi)
            else -> context.getString(R.string.status_enqueued)
        }
    }

    private fun Progress?.describe(): String {
        if (this == null) return context.getString(R.string.status_fetching_video_info)
        if (stage == Progress.Stage.Processing) return context.getString(R.string.state_processing)
        return listOfNotNull(
                fraction?.let(percentFormat::format),
                bytesPerSecond?.let { context.getString(R.string.speed, it.toSizeText(context)) },
            )
            .joinToString(" · ")
    }

    fun showResult(task: Task) {
        if (!areResultsWanted()) return
        val builder =
            NotificationCompat.Builder(context, RESULTS)
                .setSmallIcon(R.drawable.ic_stat_selkie)
                .setContentTitle(task.title)
                .setAutoCancel(true)
        when (val state = task.state) {
            is TaskState.Completed ->
                builder
                    .setContentText(context.getString(R.string.download_finish_notification))
                    .setContentIntent(state.files.firstOrNull()?.let(::openFile) ?: openApp())

            is TaskState.Failed ->
                builder
                    .setContentText(context.getString(state.error.step.message))
                    .setContentIntent(openApp())
                    .addAction(0, context.getString(R.string.retry), retry(task))

            else -> return
        }
        show(RESULT_ID, task.id, builder.build())
    }

    fun hideResult(taskId: String) = manager.cancel(taskId, RESULT_ID)

    // Showing nothing is right if there is no permission.
    @Suppress("MissingPermission")
    private fun show(id: Int, tag: String?, notification: Notification) {
        if (manager.areNotificationsEnabled()) manager.notify(tag, id, notification)
    }

    private fun openApp(): PendingIntent =
        activity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN))

    private fun openFile(path: String): PendingIntent? =
        FileUtil.createIntentForOpeningFile(path)?.let(::activity)

    private fun activity(intent: Intent): PendingIntent =
        PendingIntent.getActivity(context, 0, intent, FLAGS)

    private fun cancel(task: Task) = broadcast(TaskActionReceiver.ACTION_CANCEL, task)

    private fun retry(task: Task) = broadcast(TaskActionReceiver.ACTION_RETRY, task)

    private fun broadcast(action: String, task: Task): PendingIntent {
        // Without the ID in the data Android would take the intents of all tasks for the same.
        val intent =
            Intent(context, TaskActionReceiver::class.java)
                .setAction(action)
                .setData("selkie:${task.id}".toUri())
        return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
    }

    companion object {
        const val ONGOING_ID = 1
        private const val RESULT_ID = 2
        private const val RUNNING = "running"
        private const val RESULTS = "results"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        private val percentFormat: NumberFormat
            get() = NumberFormat.getPercentInstance()

        private fun Float?.toPercent(): Int = ((this ?: 0f) * 100).roundToInt()

        /** Null if nobody knows anything. Tasks that do not know it yet are at the beginning. */
        private fun List<Task>.averageOf(fraction: (Task) -> Float?): Float? {
            val known = map(fraction)
            return if (known.all { it == null }) null
            else known.sumOf { it?.toDouble() ?: 0.0 }.toFloat() / size
        }
    }
}
