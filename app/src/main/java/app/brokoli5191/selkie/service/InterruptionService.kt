package app.brokoli5191.selkie.service

import android.app.ActivityManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.download.FileTaskStore
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * Tells about downloads that have ended together with the app. As long as that lives,
 * [InterruptionWatch] moves this job ahead, so it only gets its turn when nobody does so any more.
 *
 * It has a process of its own. In that of the app, downloads that wait for a network would go on by
 * themselves, and nothing shall begin before somebody wants it to.
 */
class InterruptionService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        val tasks = FileTaskStore(FileTaskStore.fileIn(this)).peek().filter { it.state.isActive }
        when {
            tasks.isEmpty() -> Unit
            // It has slept together with the phone, or Android has frozen it.
            isAppRunning() -> schedule(this, Lead.WhileWaiting)
            else ->
                lastInterruption()?.let {
                    // Without the setting, there would be no job.
                    DownloadNotifications(this) { true }.showInterrupted(tasks, it)
                }
        }
        return false
    }

    override fun onStopJob(params: JobParameters?) = false

    private fun isAppRunning() =
        getSystemService<ActivityManager>()!!.runningAppProcesses.orEmpty().any {
            it.processName == packageName
        }

    /**
     * How far the job is ahead of the app.
     *
     * @property deadline when it is its turn at the latest, as far as Android allows it
     */
    enum class Lead(val delay: Duration, val deadline: Duration?) {
        /**
         * Without the deadline, Android could wait half an hour more until other apps have jobs as
         * well. Less than a quarter of an hour in between can be an error since version 15.
         */
        WhileRunning(5.minutes, deadline = 20.minutes),

        /** The phone sleeps most of the time then, and a deadline would wake it up. */
        WhileWaiting(1.hours, deadline = null),
    }

    companion object {
        /** The end of the name that the manifest gives to the process. */
        const val PROCESS = ":watch"
        private const val TAG = "InterruptionService"
        private const val JOB_ID = 1

        /** Takes the place of the job that is there already. */
        fun schedule(context: Context, lead: Lead) {
            val service = ComponentName(context, InterruptionService::class.java)
            val job =
                JobInfo.Builder(JOB_ID, service).setMinimumLatency(lead.delay.inWholeMilliseconds)
            lead.deadline?.let { job.setOverrideDeadline(it.inWholeMilliseconds) }
            context.withJobs { schedule(job.build()) }
        }

        fun cancel(context: Context) {
            context.withJobs { cancel(JOB_ID) }
        }

        /** Android forgets it when the user stops the app, and after a restart of the phone. */
        fun isScheduled(context: Context): Boolean =
            context.withJobs { getPendingJob(JOB_ID) } != null

        /**
         * On some phones, the scheduler fails for reasons of its own. This is only about a message,
         * and no download shall end because of that.
         */
        private fun <T> Context.withJobs(action: JobScheduler.() -> T): T? = runCatching {
            getSystemService<JobScheduler>()!!.action()
        }
            .onFailure { Log.w(TAG, "The scheduler does not work", it) }
            .getOrNull()
    }
}
