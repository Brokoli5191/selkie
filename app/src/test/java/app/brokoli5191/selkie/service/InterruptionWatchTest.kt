package app.brokoli5191.selkie.service

import android.app.ApplicationExitInfo
import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.service.InterruptionService.Lead
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class InterruptionWatchTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val jobs = context.getSystemService<JobScheduler>()!!
    private val manager = shadowOf(context.getSystemService<NotificationManager>())
    private var areResultsWanted = true
    private val notifications = DownloadNotifications(context) { areResultsWanted }

    private val otters = video("Otters", TaskState.Downloading)
    /** This one has ended together with the app as well, but long before. */
    private val puffins = video("Puffins", TaskState.Canceled(isInterrupted = true))
    private lateinit var queue: TestQueue
    private lateinit var watch: InterruptionWatch

    private val job: JobInfo?
        get() = jobs.allPendingJobs.singleOrNull()

    private val message: Notification?
        get() = manager.allNotifications.singleOrNull()

    private fun startApp(vararg stored: Task) {
        queue = TestQueue(stored.asList())
        watch = InterruptionWatch(context, queue.downloader, notifications)
        startKoin {
            modules(
                module {
                    single { queue.downloader }
                    single { notifications }
                },
            )
        }
        watch.start(queue.scope)
        queue.settle()
    }

    /** Something else than the user has started the app again, and before the job had its turn. */
    private fun startInBackgroundAfter(reason: Int) {
        context.addExit(reason)
        InterruptionService.schedule(context, Lead.WhileRunning)
        startApp(otters, puffins)
    }

    private fun waitFor(time: Duration) {
        queue.scheduler.advanceTimeBy(time.inWholeMilliseconds)
        queue.settle()
    }

    @After
    fun tearDown() {
        stopKoin()
        queue.close()
    }

    @Test
    fun `a job is there from the first download to the last`() {
        startApp()
        assertNull(job)

        val tasks = List(2) { queue.add(video()) }
        assertEquals(5.minutes.inWholeMilliseconds, job?.minLatencyMillis)
        assertEquals(20.minutes.inWholeMilliseconds, job?.maxExecutionDelayMillis)

        queue.complete(tasks[0])
        assertNotNull(job)
        queue.complete(tasks[1])
        assertNull(job)
    }

    @Test
    fun `the job moves ahead now and then, and not with every progress`() {
        startApp()
        val task = queue.add(video())
        waitFor(10.seconds)

        repeat(3) {
            jobs.cancelAll()
            waitFor(2.minutes)
            queue.report(task, Progress(fraction = it / 10f))
            assertNull(job)
            waitFor(30.seconds)
            assertNotNull(job)
        }
    }

    @Test
    fun `has time if downloads only wait`() {
        startApp()
        queue.network.value = NetworkState(isConnected = true, isMetered = true)
        queue.settle()
        queue.add(video())

        assertEquals(1.hours.inWholeMilliseconds, job?.minLatencyMillis)
        assertEquals(0L, job?.maxExecutionDelayMillis)
    }

    @Test
    fun `there is no job if nobody wants to hear of it`() {
        startApp()
        val task = queue.add(video())
        assertNotNull(job)

        areResultsWanted = false
        waitFor(3.minutes)
        assertNull(job)

        queue.complete(task)
        queue.add(video())
        assertNull(job)
    }

    @Test
    fun `the app says it if the job comes too late`() {
        startInBackgroundAfter(ApplicationExitInfo.REASON_LOW_MEMORY)
        assertNull(message)

        waitFor(6.seconds)

        assertEquals("Interrupted: Otters", message?.title)
        assertNull(job)
    }

    @Test
    fun `nobody hears twice of the same download`() {
        // The job is gone as soon as it had its turn.
        startApp(otters)

        waitFor(6.seconds)

        assertNull(message)
    }

    @Test
    fun `whoever has ended the app does not have to hear it`() {
        startInBackgroundAfter(ApplicationExitInfo.REASON_USER_REQUESTED)

        waitFor(6.seconds)

        assertNull(message)
    }

    @Test
    fun `whoever opens the app sees it there`() {
        startInBackgroundAfter(ApplicationExitInfo.REASON_LOW_MEMORY)

        watch.onAppOpened()
        waitFor(6.seconds)

        assertNull(message)
        assertNull(job)
    }

    @Test
    fun `the message goes away when somebody opens the app`() {
        startInBackgroundAfter(ApplicationExitInfo.REASON_LOW_MEMORY)
        waitFor(6.seconds)
        assertNotNull(message)

        watch.onAppOpened()

        assertNull(message)
    }

    @Test
    fun `the message goes away when the downloads go on`() {
        startInBackgroundAfter(ApplicationExitInfo.REASON_LOW_MEMORY)
        waitFor(6.seconds)
        assertNotNull(message)

        queue.downloader.restart(otters.id)
        queue.settle()

        assertNull(message)
    }

    @Test
    fun `the button goes on with the downloads of the message and with no others`() {
        startInBackgroundAfter(ApplicationExitInfo.REASON_LOW_MEMORY)
        waitFor(6.seconds)

        message!!.press(context)
        queue.settle()

        assertTrue(queue.isRunning(otters))
        assertFalse(queue.isRunning(puffins))
        assertNull(message)
        assertNotNull(job)
    }

    // Android would refuse an intent that names them all.
    @Test
    fun `the button goes on with thousands of downloads`() {
        val many = List(1_500) { video("$it", otters.state) }
        startApp(*many.toTypedArray())
        notifications.showInterrupted(many, Interruption.Memory)

        message!!.press(context)
        queue.settle()

        assertEquals(0, queue.downloader.tasks.value.count { it.state.isStopped })
    }
}
