package app.brokoli5191.selkie.service

import android.content.Context
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.service.InterruptionService.Lead
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Makes sure that somebody hears of it if Android ends the app in the middle of a download. After
 * that, the app cannot say anything any more. So there is a job that does it instead, and this
 * moves it ahead for as long as the app lives.
 */
class InterruptionWatch(
    private val context: Context,
    private val downloader: Downloader,
    private val notifications: DownloadNotifications,
) {
    private val isOpened = CompletableDeferred<Unit>()

    fun start(scope: CoroutineScope) {
        scope.launch {
            val cutOff = downloader.awaitTasks()
            if (cutOff.isNotEmpty()) {
                tellUnlessOpened(cutOff)
                launch { hideWhenAllGoOn(cutOff) }
            }
            moveJobAhead()
        }
    }

    /** Home shows what was interrupted, so nobody has to say it any more. */
    fun onAppOpened() {
        isOpened.complete(Unit)
        notifications.hideInterrupted()
    }

    /**
     * Not only the user starts the app. The tile does so whenever somebody opens the quick
     * settings, and the job would not find anything any more that was still going on. If it has not
     * had its turn yet, nobody has been told.
     */
    private suspend fun tellUnlessOpened(cutOff: Set<String>) {
        withTimeoutOrNull(TIME_TO_OPEN) { isOpened.await() }
        if (isOpened.isCompleted || !InterruptionService.isScheduled(context)) return
        val tasks = downloader.tasks.value.filter { it.isInterruptedIn(cutOff) }
        context.lastInterruption()?.let { notifications.showInterrupted(tasks, it) }
    }

    private suspend fun hideWhenAllGoOn(cutOff: Set<String>) {
        downloader.tasks.first { tasks -> tasks.none { it.isInterruptedIn(cutOff) } }
        notifications.hideInterrupted()
    }

    /** Others in the list may have stopped long ago. */
    private fun Task.isInterruptedIn(cutOff: Set<String>) = id in cutOff && state.wasInterrupted

    private suspend fun moveJobAhead() =
        downloader.tasks
            .map { it.lead }
            .distinctUntilChanged()
            .collectLatest { lead ->
                while (lead != null) {
                    if (notifications.areResultsWanted())
                        InterruptionService.schedule(context, lead)
                    else InterruptionService.cancel(context)
                    delay(lead.delay / 2)
                }
                InterruptionService.cancel(context)
            }

    /** Null if nothing would be cut off. */
    private val List<Task>.lead: Lead?
        get() =
            when {
                any { it.state.keepsAwake } -> Lead.WhileRunning
                any { it.state.isActive } -> Lead.WhileWaiting
                else -> null
            }

    private companion object {
        /** So long after the app has started, there should be a window if somebody wants one. */
        val TIME_TO_OPEN = 5.seconds
    }
}
