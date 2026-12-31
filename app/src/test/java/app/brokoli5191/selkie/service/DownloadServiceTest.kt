package app.brokoli5191.selkie.service

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Application
import android.app.ForegroundServiceStartNotAllowedException
import android.app.LocaleManager
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.LocaleList
import android.os.Looper
import android.os.Process
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.NetworkState
import java.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowPowerManager

@RunWith(RobolectricTestRunner::class)
class DownloadServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = shadowOf(context.getSystemService<NotificationManager>())
    private val queue = TestQueue()
    private val controller = Robolectric.buildService(DownloadService::class.java)
    private val service
        get() = shadowOf(controller.get())

    private val isAwake: Boolean
        get() = ShadowPowerManager.getLatestWakeLock()?.isHeld == true

    @Before
    fun setUp() {
        ShadowPowerManager.clearWakeLocks()
        startKoin { modules(notificationsAnd(queue)) }
    }

    private fun notificationsAnd(queue: TestQueue) = module {
        single { queue.downloader }
        single { DownloadNotifications(context) { true } }
    }

    @After
    fun tearDown() {
        stopKoin()
        queue.close()
    }

    private fun startService() {
        controller.create().startCommand(0, 1)
        queue.settle()
    }

    private fun waitFor(time: Duration) = shadowOf(Looper.getMainLooper()).idleFor(time)

    /** @param importance what Selkie is to Android in this moment */
    private fun promisesToHurry(importance: Int): Boolean {
        val process = RunningAppProcessInfo(context.packageName, Process.myPid(), emptyArray())
        process.importance = importance
        shadowOf(context.getSystemService<ActivityManager>()).setProcesses(listOf(process))
        var isPromised = false
        val phone =
            object : ContextWrapper(context) {
                override fun startForegroundService(service: Intent): ComponentName? {
                    isPromised = true
                    return super.startForegroundService(service)
                }
            }
        assertTrue(DownloadService.start(phone))
        assertNotNull(shadowOf(context as Application).nextStartedService)
        return isPromised
    }

    // Android 8 ends the app if the service is not in the foreground five seconds after that.
    @Test
    fun `promises to hurry only if nobody looks at Selkie`() {
        assertFalse(promisesToHurry(RunningAppProcessInfo.IMPORTANCE_FOREGROUND))
        assertFalse(promisesToHurry(RunningAppProcessInfo.IMPORTANCE_VISIBLE))
        assertTrue(promisesToHurry(RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE))
        assertTrue(promisesToHurry(RunningAppProcessInfo.IMPORTANCE_CACHED))
    }

    @Test
    fun `runs in the foreground while something downloads`() {
        queue.add(video("Otters"))

        startService()

        assertEquals("Otters", manager.getNotification(service.lastForegroundNotificationId).title)
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            controller.get().foregroundServiceType,
        )
        assertFalse(service.isStoppedBySelf)
    }

    // Android delivers a start late if the app has died in between.
    @Test
    fun `does not end before it knows what there is to do`() {
        val offline = TaskState.WaitingForNetwork(TaskState.Reason.Offline)
        val task = video(state = offline)
        val queue = TestQueue(listOf(task))
        stopKoin()
        startKoin { modules(notificationsAnd(queue)) }

        controller.create().startCommand(0, 1)
        queue.settle()

        assertTrue(queue.isRunning(task))
        assertFalse(service.isStoppedBySelf)
        queue.close()
    }

    @Test
    fun `is not started again by Android, because that would be from the background`() {
        queue.add(video())

        val result = controller.create().get().onStartCommand(null, 0, 1)

        assertEquals(Service.START_NOT_STICKY, result)
    }

    @Test
    fun `keeps the promise of a foreground service if everything is done before it starts`() {
        startService()

        // Android would crash the app without this, even if there is nothing left to do.
        assertEquals(DownloadNotifications.ONGOING_ID, service.lastForegroundNotificationId)
        assertTrue(service.isStoppedBySelf)
        assertEquals(0, manager.size())
    }

    @Test
    fun `enters the foreground after every start`() {
        queue.add(video())
        startService()
        controller.get().stopForeground(Service.STOP_FOREGROUND_REMOVE)

        controller.startCommand(0, 2)

        assertFalse(service.isForegroundStopped)
        assertNotNull(manager.getNotification(DownloadNotifications.ONGOING_ID))
    }

    @Test
    fun `ends with the last download and takes its notification along`() {
        val first = queue.add(video())
        val second = queue.add(video())
        startService()

        queue.complete(first)
        assertFalse(service.isStoppedBySelf)

        queue.complete(second)
        waitFor(Duration.ofSeconds(5))
        assertTrue(service.isStoppedBySelf)
        assertEquals(0, manager.size())
    }

    @Test
    fun `stays while downloads wait for Wi-Fi`() {
        val task = queue.add(video())
        startService()

        queue.network.value = NetworkState(isConnected = true, isMetered = true)
        queue.settle()
        waitFor(Duration.ofHours(1))

        assertFalse(queue.isRunning(task))
        assertFalse(service.isStoppedBySelf)
        assertEquals(
            "Waiting for Wi-Fi",
            manager.getNotification(DownloadNotifications.ONGOING_ID).title,
        )
    }

    @Test
    fun `gives up quietly if Android does not let it into the foreground`() {
        queue.add(video())
        controller.create()
        service.setThrowInStartForeground(ForegroundServiceStartNotAllowedException("no"))

        controller.startCommand(0, 1)
        queue.settle()

        assertTrue(service.isStoppedBySelf)
        assertFalse(isAwake)
    }

    // ActivityManagerService crashes the app if a service is stopped after startForegroundService()
    // and before startForeground(). Only stopSelfResult(startId) leaves such a new start alone.
    @Test
    fun `does not stop a start that it has not seen yet`() {
        val task = queue.add(video())
        startService()
        controller.startCommand(0, 2)

        queue.complete(task)

        assertEquals(2, maxOf(service.stopSelfId, service.stopSelfResultId))
    }

    @Test
    fun `is there again for a download that comes while it ends`() {
        // The service and the observer run on different threads, and either can be the slower one.
        val slow = TestQueue()
        val application = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val notifications = DownloadNotifications(context) { true }
        QueueObserver(context, queue.downloader, notifications, onQueueEmpty = {}).start(slow.scope)
        val first = queue.add(video())
        slow.settle()
        assertNotNull(application.nextStartedService)
        startService()

        queue.complete(first)
        assertTrue(service.isStoppedBySelf)
        val second = queue.add(video())
        slow.settle()
        controller.destroy()
        queue.settle()
        slow.settle()

        assertTrue(queue.isRunning(second))
        assertNotNull(application.nextStartedService)
        slow.close()
    }

    @Test
    fun `shows the latest progress after a second at most`() {
        val task = queue.add(video())
        startService()

        queue.report(task, Progress(fraction = 0.1f))
        queue.report(task, Progress(fraction = 0.5f))
        waitFor(Duration.ofSeconds(1))

        assertEquals(50, manager.getNotification(DownloadNotifications.ONGOING_ID).percent)
    }

    // Nothing else may happen for a long time, for example while everything waits for Wi-Fi.
    @Test
    fun `speaks another language as soon as Selkie does`() {
        queue.add(video())
        startService()
        waitFor(Duration.ofSeconds(1))
        fun button() =
            manager.getNotification(DownloadNotifications.ONGOING_ID).actions.first().title
        assertEquals("Cancel", button())

        val locales = context.getSystemService<LocaleManager>()!!
        locales.applicationLocales = LocaleList.forLanguageTags("de")
        GlobalContext.get().get<DownloadNotifications>().createChannels()
        waitFor(Duration.ofSeconds(1))

        assertEquals("Abbrechen", button())
    }

    @Test
    fun `keeps the processor awake for as long as a download takes`() {
        val task = queue.add(video())
        startService()
        assertTrue(isAwake)

        waitFor(Duration.ofHours(3))
        assertTrue(isAwake)

        queue.complete(task)
        assertFalse(isAwake)
    }

    @Test
    fun `lets the processor sleep while it waits for a network`() {
        queue.add(video())
        startService()

        queue.network.value = NetworkState(isConnected = true, isMetered = true)
        queue.settle()
        assertFalse(isAwake)

        queue.network.value = NetworkState(isConnected = true)
        queue.settle()
        assertTrue(isAwake)
    }

    // Otherwise the few minutes until the next attempt could become hours.
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `keeps the processor awake while a website gets some time`() {
        val task = queue.add(video())
        startService()

        queue.fail(task, TaskError(ErrorCategory.Network, "timed out", TaskError.Step.Download))
        queue.scheduler.advanceTimeBy(2_000)
        queue.settle()

        assertFalse(queue.isRunning(task))
        assertTrue(isAwake)
        assertFalse(service.isStoppedBySelf)
    }

    // The queue holds back new downloads while yt-dlp is updated. If the phone falls asleep in that
    // time, neither the update nor the download goes on until somebody turns on the screen.
    @Test
    fun `keeps the processor awake while a download waits for its turn`() {
        queue.isHeld.value = true
        queue.add(video())

        startService()

        assertTrue(isAwake)
    }

    @Test
    fun `lets go of the processor when Android destroys it`() {
        queue.add(video())
        startService()

        controller.destroy()

        assertFalse(isAwake)
    }

    @Test
    fun `goes on when the app is swiped away`() {
        val task = queue.add(video())
        startService()

        controller.get().onTaskRemoved(null)
        queue.settle()

        assertFalse(service.isStoppedBySelf)
        assertTrue(queue.isRunning(task))
    }

    // Some phones end the app then.
    @Test
    fun `whoever swipes the app away does not hear that it has ended`() {
        queue.add(video())
        startService()
        InterruptionService.schedule(context, InterruptionService.Lead.WhileRunning)

        controller.get().onTaskRemoved(null)

        assertFalse(InterruptionService.isScheduled(context))
    }
}
