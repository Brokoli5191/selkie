package app.brokoli5191.selkie.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.os.ConfigurationCompat
import app.brokoli5191.selkie.MainActivity
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Consent
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.breakStatuses
import app.brokoli5191.selkie.download.needSpace
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.errors.isNoFailure
import app.brokoli5191.selkie.settings.inChosenLanguage
import app.brokoli5191.selkie.storage.SavedFiles
import app.brokoli5191.selkie.storage.storageSettings
import app.brokoli5191.selkie.ui.settings.backgroundSettings
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What Selkie shows in the notification area: one notification for everything that is going on, and
 * one for each task that has ended.
 *
 * @param areResultsWanted the setting. The first notification belongs to the service and stays.
 */
class DownloadNotifications(
    private val context: Context,
    val areResultsWanted: () -> Boolean,
) {
    private val manager = NotificationManagerCompat.from(context)

    private val texts: Context
        get() = context.inChosenLanguage()

    private val mutableLanguage = MutableStateFlow<Locale?>(null)

    /** That of the latest texts. What Android shows already keeps the one that it had. */
    val language: StateFlow<Locale?> = mutableLanguage.asStateFlow()

    /**
     * Android keeps the names, so they are given again after the language has changed.
     *
     * @param texts has the language of the names
     */
    fun createChannels(texts: Context = this.texts) {
        mutableLanguage.value = ConfigurationCompat.getLocales(texts.resources.configuration)[0]
        // Low means without a sound. Nobody wants to hear one for each video of a playlist.
        val low = NotificationManagerCompat.IMPORTANCE_LOW
        manager.createNotificationChannelsCompat(
            listOf(
                channel(RUNNING, texts.getString(R.string.channel_running), low),
                channel(FINISHED, texts.getString(R.string.channel_finished), low),
                channel(
                    FAILED,
                    texts.getString(R.string.channel_failed),
                    NotificationManagerCompat.IMPORTANCE_DEFAULT,
                ),
            ),
        )
    }

    private fun channel(id: String, name: String, importance: Int) =
        NotificationChannelCompat.Builder(id, importance).setName(name).build()

    fun showOngoing(tasks: List<Task>, progress: Map<String, Progress>) =
        show(ONGOING_ID, null, ongoing(tasks, progress))

    fun ongoing(tasks: List<Task>, progress: Map<String, Progress>): Notification {
        val texts = texts
        val active = tasks.filter { it.state.isActive }
        val running = active.filter { it.state.isRunning }
        val reason = active.reasonToWait().takeIf { running.isEmpty() }
        // Whatever somebody can do something about comes first.
        val rest =
            active.breakStatuses().firstOrNull().takeIf {
                running.isEmpty() &&
                    !active.needSpace &&
                    (reason == null || reason == TaskState.Reason.NoAnswer)
            }
        val fraction = running.averageOf { progress[it.id]?.fraction }
        val builder =
            NotificationCompat.Builder(context, RUNNING)
                .setSmallIcon(R.drawable.ic_stat_selkie)
                .setContentTitle(rest?.title(texts) ?: titleFor(active, reason, texts))
                .setContentText(
                    rest?.message(texts, isShort = true)
                        ?: textFor(running, reason, progress, texts),
                )
                .setContentIntent(openApp())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                // Android 16 and later can show this in the status bar and on the lock screen.
                .setRequestPromotedOngoing(running.isNotEmpty())
        if (running.isNotEmpty()) {
            builder.setProgress(100, (fraction ?: 0f).toPercent(), fraction == null)
            val recorded = running.singleOrNull()?.let { progress[it.id]?.secondsRecorded }
            (recorded?.toLengthText(texts) ?: fraction?.toPercentText(texts))?.let(
                builder::setShortCriticalText,
            )
        }
        reason?.consent?.let { builder.addAction(0, texts.getString(it.label), allow(it)) }
        if (running.isEmpty() && active.needSpace) {
            builder.addAction(0, texts.getString(R.string.free_up_space), openStorageSettings())
        }
        // The one that stands in the title, or else the only one there is.
        (running.singleOrNull() ?: active.singleOrNull())
            ?.takeIf { it.canBeStopped }
            ?.let {
                val text = if (it.isRecording) R.string.stop_recording else R.string.cancel
                builder.addAction(0, texts.getString(text), cancel(it))
            }
        if (active.size > 1) {
            builder.addAction(0, texts.getString(R.string.cancel_all), cancelAll())
        }
        return builder.build()
    }

    /** What the phone lacks counts for all of them, and a website only for its own downloads. */
    private fun List<Task>.reasonToWait(): TaskState.Reason? {
        val reasons = mapNotNull { (it.state as? TaskState.WaitingForNetwork)?.reason }
        return reasons.firstOrNull { it != TaskState.Reason.NoAnswer } ?: reasons.firstOrNull()
    }

    /** Whether it only says how things are, and not that something waits because of them. */
    private val TaskState.Reason.isExplanation: Boolean
        get() = consent == Consent.MeteredWifi

    private fun titleFor(active: List<Task>, reason: TaskState.Reason?, texts: Context): String {
        val running = active.filter { it.state.isRunning }
        return when {
            running.size == 1 -> running.single().nameFor(texts)
            running.isNotEmpty() ->
                texts.resources.getQuantityString(
                    R.plurals.downloads_running,
                    running.size,
                    running.size,
                )

            reason == null && active.needSpace -> texts.getString(R.string.state_waiting_for_space)
            reason == null || reason.isExplanation -> texts.getString(R.string.status_enqueued)
            else -> texts.getString(reason.message)
        }
    }

    private fun textFor(
        running: List<Task>,
        reason: TaskState.Reason?,
        progress: Map<String, Progress>,
        texts: Context,
    ): String {
        val task = running.singleOrNull()
        return when {
            task != null -> describe(task, progress[task.id], texts)
            reason?.isExplanation == true -> texts.getString(reason.message)
            else -> running.map { it.nameFor(texts) }.distinct().joined(texts)
        }
    }

    /** The lock screen shows notifications, and Android remembers them for a day. */
    private fun Task.nameFor(texts: Context): String =
        if (isPrivate) texts.getString(R.string.private_mode) else title

    private fun describe(task: Task, progress: Progress?, texts: Context): String {
        progress?.text?.let {
            return texts.getString(it)
        }
        if (task.state == TaskState.LookingUp) {
            return texts.getString(R.string.status_fetching_video_info)
        }
        (task.state as? TaskState.Updating)?.let {
            return texts.getString(updateText(it.error, it.isWaiting))
        }
        val numbers =
            listOfNotNull(
                progress?.secondsRecorded?.toLengthText(texts),
                progress?.bytesRecorded?.toSizeText(texts),
                progress?.fraction?.toPercentText(texts),
                progress?.bytesPerSecond?.let {
                    texts.getString(R.string.speed, it.toSizeText(texts))
                },
            )
        // A percentage speaks for itself, a time does not.
        val needsWord = numbers.isEmpty() || task.recording != null
        val word = texts.getString(task.downloadingText).takeIf { needsWord }
        return (listOfNotNull(word) + numbers).joined(texts)
    }

    fun showResult(task: Task) {
        if (!areResultsWanted()) return
        val texts = texts
        val state = task.state
        val isFailure = state is TaskState.Failed && !state.error.category.isNoFailure
        val builder = result(if (isFailure) FAILED else FINISHED, task.nameFor(texts))
        when (state) {
            is TaskState.Completed -> {
                val text =
                    if (state.missing == 0) texts.getString(R.string.download_finish_notification)
                    else
                        texts.resources.getQuantityString(
                            R.plurals.files_not_downloaded,
                            state.missing,
                            state.missing,
                        )
                builder
                    .setContentText(text)
                    .setContentIntent(state.files.firstOrNull()?.let(::openFile) ?: openApp())
            }

            is TaskState.Failed -> {
                val title = state.error.headline(texts)
                val advice = state.error.advice(task.wasRepaired, texts)
                val all = listOfNotNull(title, advice).joinToString("\n")
                builder
                    .setContentText(title)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(all))
                    .setContentIntent(openApp())
                when (task.remedy) {
                    Remedy.Retry ->
                        builder.addAction(0, texts.getString(R.string.retry), retry(task))

                    Remedy.UpdateAndRetry ->
                        builder.addAction(
                            0,
                            texts.getString(R.string.update_and_retry),
                            updateAndRetry(task),
                        )

                    // Everything else needs the app.
                    else -> Unit
                }
            }

            else -> return
        }
        if (isFailure) {
            builder.setGroup(FAILED).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
        }
        makeRoomForResult()
        show(RESULT_ID, task.id, builder.build())
        if (isFailure) show(FAILURES_ID, null, failures(texts))
    }

    private fun result(channel: String, title: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_selkie)
            .setContentTitle(title)
            .setAutoCancel(true)

    /**
     * Stands above all failures and makes the sound for them, but only when it is new. A playlist
     * can fail thirty times in a row.
     *
     * If they were only silent, older versions of Android would not put them together, and each
     * would have a row of its own.
     */
    private fun failures(texts: Context): Notification =
        result(FAILED, texts.getString(R.string.channel_failed))
            .setContentIntent(openApp())
            .setGroup(FAILED)
            .setGroupSummary(true)
            .setOnlyAlertOnce(true)
            // Android 7 has no channels.
            .setDefaults(NotificationCompat.DEFAULT_SOUND)
            .build()

    /**
     * One for all downloads that wait for space, however many there are. Nobody has to look for it
     * on Home, and nothing goes on before somebody does something.
     */
    fun showFullStorage() {
        if (!areResultsWanted()) return
        val texts = texts
        val notification =
            result(FAILED, texts.getString(R.string.problem_storage))
                .setContentText(texts.getString(R.string.goes_on_with_space))
                .setContentIntent(openApp())
                .setDefaults(NotificationCompat.DEFAULT_SOUND)
                .addAction(0, texts.getString(R.string.free_up_space), openStorageSettings())
                .build()
        show(FULL_STORAGE_ID, null, notification)
    }

    fun hideFullStorage() = manager.cancel(FULL_STORAGE_ID)

    /**
     * Says that these downloads have ended together with the app. It makes no sound, because
     * nothing is lost and there is no hurry.
     */
    fun showInterrupted(tasks: List<Task>, interruption: Interruption) {
        if (!areResultsWanted() || tasks.isEmpty()) return
        val texts = texts
        val single = tasks.singleOrNull()
        val title =
            if (single != null) {
                texts.getString(R.string.download_interrupted, single.nameFor(texts))
            } else {
                texts.resources.getQuantityString(
                    R.plurals.downloads_interrupted,
                    tasks.size,
                    tasks.size,
                )
            }
        val reason = texts.getString(interruption.message)
        val all = "$reason\n${texts.getString(R.string.nothing_is_lost)}"
        val button = if (single != null) R.string.resume else R.string.resume_all
        val builder =
            result(RUNNING, title)
                .setContentText(reason)
                .setStyle(NotificationCompat.BigTextStyle().bigText(all))
                .setContentIntent(openApp())
                .addAction(0, texts.getString(button), resume(tasks))
        if (interruption == Interruption.Power) {
            val allow = activity(context.backgroundSettings())
            builder.addAction(0, texts.getString(R.string.allow_in_background), allow)
        }
        show(INTERRUPTED_ID, null, builder.build())
    }

    fun hideInterrupted() = manager.cancel(INTERRUPTED_ID)

    /** Android gives every app 50 places and ignores what comes after that. */
    private fun makeRoomForResult() {
        val results = manager.activeNotifications.filter { it.id == RESULT_ID }
        hideResults(
            results.sortedByDescending { it.postTime }.drop(MAX_RESULTS - 1).map { it.tag },
        )
    }

    /**
     * Takes all of them at once. Android needs a moment to remove each, so one after the other
     * would always find some that are still there.
     */
    fun hideResults(taskIds: Collection<String>) {
        if (taskIds.isEmpty()) return
        taskIds.forEach { manager.cancel(it, RESULT_ID) }
        val others = manager.activeNotifications.filter { it.id == RESULT_ID && it.tag !in taskIds }
        // Android only does this by itself when somebody opens or swipes away the last failure.
        if (others.none { it.notification.group == FAILED }) manager.cancel(FAILURES_ID)
    }

    // Showing nothing is right if there is no permission.
    @Suppress("MissingPermission")
    private fun show(id: Int, tag: String?, notification: Notification) {
        if (manager.areNotificationsEnabled()) manager.notify(tag, id, notification)
    }

    private fun openApp(): PendingIntent =
        activity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN))

    private fun openStorageSettings(): PendingIntent = activity(storageSettings())

    private fun openFile(path: String): PendingIntent? =
        SavedFiles(context).viewIntent(path)?.let(::activity)

    private fun activity(intent: Intent): PendingIntent =
        PendingIntent.getActivity(context, 0, intent, FLAGS)

    private fun cancel(task: Task) = broadcast(TaskActionReceiver.ACTION_CANCEL, task)

    private fun cancelAll() = broadcast(TaskActionReceiver.ACTION_CANCEL_ALL)

    private fun allow(consent: Consent) =
        broadcast(
            when (consent) {
                Consent.MobileData -> TaskActionReceiver.ACTION_USE_MOBILE_DATA
                Consent.MeteredWifi -> TaskActionReceiver.ACTION_USE_METERED_WIFI
            },
        )

    private fun resume(tasks: List<Task>) =
        broadcast(TaskActionReceiver.ACTION_RESUME) {
            // Android refuses an intent that is larger than about a megabyte.
            if (tasks.size <= MAX_NAMED) {
                putExtra(TaskActionReceiver.TASK_IDS, tasks.map(Task::id).toTypedArray())
            }
        }

    private fun retry(task: Task) = broadcast(TaskActionReceiver.ACTION_RETRY, task)

    private fun updateAndRetry(task: Task) = broadcast(TaskActionReceiver.ACTION_UPDATE, task)

    private fun broadcast(
        action: String,
        task: Task? = null,
        more: Intent.() -> Unit = {},
    ): PendingIntent {
        // Without the ID in the data Android would take the intents of all tasks for the same.
        val intent =
            Intent(context, TaskActionReceiver::class.java)
                .setAction(action)
                .setData(task?.let { "selkie:${it.id}".toUri() })
                .apply(more)
        return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
    }

    companion object {
        const val ONGOING_ID = 1
        private const val RESULT_ID = 2
        private const val FAILURES_ID = 3
        private const val FULL_STORAGE_ID = 4
        private const val INTERRUPTED_ID = 5
        private const val MAX_RESULTS = 20
        private const val MAX_NAMED = 1_000
        private const val RUNNING = "running"
        private const val FINISHED = "finished"
        private const val FAILED = "failed"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        /** Null if nobody knows anything. Tasks that do not know it yet are at the beginning. */
        private fun List<Task>.averageOf(fraction: (Task) -> Float?): Float? {
            val known = map(fraction)
            return if (known.all { it == null }) null
            else known.sumOf { it?.toDouble() ?: 0.0 }.toFloat() / size
        }
    }
}
