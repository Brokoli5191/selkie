package app.brokoli5191.selkie.service

import android.app.Application
import android.app.BackgroundServiceStartNotAllowedException
import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.needSpace
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.storage.FreeSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.plus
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

/** From the queue to the service and the notifications, and back through their buttons. */
@RunWith(RobolectricTestRunner::class)
class QueueObserverTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val context = MoodyContext(application)
    private val manager = shadowOf(application.getSystemService<NotificationManager>())
    private val notifications = DownloadNotifications(application) { true }
    private lateinit var queue: TestQueue

    /** How often the queue has run empty. */
    private var ends = 0

    /** Android 12 and later refuse to start a service while the app is in the background. */
    private class MoodyContext(base: Context) : ContextWrapper(base) {
        var isInBackground = false

        override fun startService(service: Intent): ComponentName? {
            if (isInBackground) throw BackgroundServiceStartNotAllowedException("no")
            return super.startService(service)
        }

        override fun startForegroundService(service: Intent): ComponentName? {
            if (isInBackground) throw ForegroundServiceStartNotAllowedException("no")
            return super.startForegroundService(service)
        }
    }

    /** What happens in the application when the process starts. */
    private fun startApp(
        stored: List<Task> = emptyList(),
        freeSpace: FreeSpace = FreeSpace.Unknown,
    ) {
        queue = TestQueue(stored, freeSpace)
        startKoin {
            modules(
                module {
                    single { queue.downloader }
                    single { notifications }
                },
            )
        }
        // On a phone, it can be there before the queue has read its file.
        observer().start(queue.scope + Dispatchers.Unconfined)
        queue.settle()
    }

    private fun observer() =
        QueueObserver(context, queue.downloader, notifications, onQueueEmpty = { ends++ })

    @After
    fun tearDown() {
        stopKoin()
        queue.close()
    }

    private fun wasServiceStarted(): Boolean =
        shadowOf(application).nextStartedService?.component?.className ==
            DownloadService::class.java.name

    private fun resultOf(task: Task) = manager.getNotification(task.id, RESULT_ID)

    private fun send(action: String, data: String?) {
        TaskActionReceiver().onReceive(application, Intent(action).setData(data?.toUri()))
        queue.settle()
    }

    @Test
    fun `starts the service once for downloads that overlap`() {
        startApp()
        assertFalse(wasServiceStarted())

        queue.add(video())
        queue.add(video())

        assertTrue(wasServiceStarted())
        assertFalse(wasServiceStarted())
    }

    @Test
    fun `starts the service again after a break`() {
        startApp()
        queue.complete(queue.add(video()))
        wasServiceStarted()

        queue.add(video())

        assertTrue(wasServiceStarted())
    }

    @Test
    fun `starts the service for downloads that waited for a network when the process died`() {
        val offline = TaskState.WaitingForNetwork(TaskState.Reason.Offline)

        startApp(listOf(video(state = offline)))

        assertTrue(wasServiceStarted())
    }

    @Test
    fun `leaves the service alone if the last session ended in the middle of a download`() {
        startApp(listOf(video(state = TaskState.Downloading)))

        assertFalse(wasServiceStarted())
    }

    @Test
    fun `downloads go on if Android refuses the service`() {
        startApp()
        context.isInBackground = true

        val task = queue.add(video())

        assertTrue(queue.isRunning(task))
    }

    @Test
    fun `asks for the service again after Android refused it once`() {
        startApp()
        context.isInBackground = true
        queue.add(video())
        assertFalse(wasServiceStarted())

        // The user opens the app and adds another one.
        context.isInBackground = false
        queue.add(video())

        assertTrue(wasServiceStarted())
    }

    @Test
    fun `says when the last download is done`() {
        startApp()
        val first = queue.add(video())
        val second = queue.add(video())
        queue.complete(first)
        assertEquals(0, ends)

        queue.fail(second)

        assertEquals(1, ends)
    }

    @Test
    fun `says so without the service as well`() {
        startApp()
        context.isInBackground = true

        queue.complete(queue.add(video()))

        assertEquals(1, ends)
    }

    @Test
    fun `results of the last session are no news`() {
        startApp(listOf(video(state = TaskState.Failed(TestQueue.ERROR))))

        assertEquals(0, manager.size())
    }

    @Test
    fun `announces results as they come`() {
        startApp()
        val good = queue.add(video("Otters"))
        val bad = queue.add(video("Puffins"))

        queue.complete(good)
        assertEquals("Otters", manager.allNotifications.single().title)

        queue.fail(bad)
        assertEquals("Download failed", resultOf(bad).text)
    }

    @Test
    fun `the button of a failed download starts it again and takes the notification away`() {
        startApp()
        val task = queue.add(video())
        queue.fail(task)

        resultOf(task).press(application)
        queue.settle()

        assertNull(resultOf(task))
        assertTrue(queue.isRunning(task))
    }

    @Test
    fun `the button for an update gets it before the next attempt`() {
        startApp()
        val task = queue.add(video())
        queue.fail(task, TestQueue.ERROR.copy(category = ErrorCategory.ExtractorBroken))

        resultOf(task).press(application)
        queue.settle()
        assertNull(resultOf(task))
        assertFalse(queue.isRunning(task))

        queue.repair.finish("2")
        queue.settle()
        assertTrue(queue.isRunning(task))
    }

    @Test
    fun `a download that fails twice for the same reason says so twice`() {
        startApp()
        val task = queue.add(video())
        queue.fail(task)
        resultOf(task).press(application)
        queue.settle()

        queue.fail(task)

        assertNotNull(resultOf(task))
    }

    @Test
    fun `starting a download again in the app takes the notification away`() {
        startApp()
        val task = queue.add(video())
        queue.fail(task)

        queue.downloader.restart(task.id)
        queue.settle()

        assertNull(resultOf(task))
    }

    @Test
    fun `nothing is left of failures that start again together`() {
        startApp()
        val tasks = List(3) { queue.add(video("Otters $it")).also { queue.fail(it) } }

        queue.downloader.restartAll(tasks)
        queue.settle()

        assertEquals(0, manager.size())
    }

    @Test
    fun `removing a download from the list takes the notification away`() {
        startApp()
        val task = queue.add(video())
        queue.fail(task)

        queue.downloader.remove(task.id)
        queue.settle()

        assertNull(resultOf(task))
    }

    @Test
    fun `the button of a running download cancels it without a result`() {
        startApp()
        val task = queue.add(video())

        notifications.ongoing(queue.downloader.tasks.value, emptyMap()).press(application)
        queue.settle()

        assertFalse(queue.isRunning(task))
        assertEquals(TaskState.Canceled(), queue.downloader.tasks.value.single().state)
        assertEquals(0, manager.size())
    }

    @Test
    fun `retry works after the process has died`() {
        val failed = video(state = TaskState.Failed(TestQueue.ERROR))
        notifications.showResult(failed)
        startApp(listOf(failed))

        send(TaskActionReceiver.ACTION_RETRY, "selkie:${failed.id}")

        assertTrue(queue.isRunning(failed))
        assertTrue(wasServiceStarted())
        assertNull(resultOf(failed))
    }

    @Test
    fun `a button for a download that is not in the list any more does no harm`() {
        startApp()

        send(TaskActionReceiver.ACTION_RETRY, "selkie:gone")
        send(TaskActionReceiver.ACTION_CANCEL, "selkie:gone")
        send(TaskActionReceiver.ACTION_CANCEL, null)

        assertTrue(queue.downloader.tasks.value.isEmpty())
        assertFalse(wasServiceStarted())
    }

    private companion object {
        const val RESULT_ID = 2
    }

    @Test
    fun `one button cancels everything`() {
        startApp()
        val tasks = List(5) { queue.add(video()) }
        val notification = notifications.ongoing(queue.downloader.tasks.value, emptyMap())

        val intent = shadowOf(notification.actions.last().actionIntent).savedIntent
        TaskActionReceiver().onReceive(application, intent)
        queue.settle()

        assertTrue(tasks.none(queue::isRunning))
        assertTrue(queue.downloader.tasks.value.all { it.state is TaskState.Canceled })
    }

    @Test
    fun `one button lets everything go on with mobile data`() {
        startApp()
        queue.network.value = NetworkState(isConnected = true, isMetered = true)
        val tasks = List(3) { queue.add(video()) }
        assertTrue(tasks.none(queue::isRunning))
        val notification = notifications.ongoing(queue.downloader.tasks.value, emptyMap())

        notification.actions.first().actionIntent.send(application, 0, null)
        queue.settle()

        assertTrue(tasks.all(queue::isRunning))
    }

    @Test
    fun `the button for a hotspot leaves mobile data alone`() {
        startApp()
        val hotspot = NetworkState(isConnected = true, isMetered = true, isWifi = true)
        queue.network.value = hotspot
        val task = queue.add(video())
        val notification = notifications.ongoing(queue.downloader.tasks.value, emptyMap())

        notification.actions.first().actionIntent.send(application, 0, null)
        queue.settle()
        assertTrue(queue.isRunning(task))

        queue.network.value = hotspot.copy(isWifi = false)
        queue.settle()
        assertFalse(queue.isRunning(task))
    }

    @Test
    fun `asks for the service again when the app can be seen`() {
        val offline = TaskState.WaitingForNetwork(TaskState.Reason.Offline)
        queue = TestQueue(listOf(video(state = offline)))
        val observer = observer()
        context.isInBackground = true
        observer.start(queue.scope)
        queue.settle()
        assertFalse(wasServiceStarted())

        context.isInBackground = false
        observer.onAppVisible()

        assertTrue(wasServiceStarted())
    }

    @Test
    fun `a full phone is announced once for all downloads`() {
        startApp(freeSpace = FreeSpace(0))
        val tasks = List(3) { queue.add(video("Otters $it")) }

        tasks.forEach { queue.fail(it, TestQueue.NO_SPACE) }

        assertTrue(queue.downloader.tasks.value.needSpace)
        val notification = manager.allNotifications.single()
        assertEquals("No space left", notification.title)
        assertEquals("As soon as there is space again, it goes on by itself.", notification.text)
        assertEquals("Free up space", notification.actions.single().title)
    }

    @Test
    fun `whoever comes back and has made room does not have to wait`() {
        startApp(freeSpace = FreeSpace(0))
        val task = queue.add(video("Otters"))
        queue.fail(task, TestQueue.NO_SPACE)
        assertFalse(queue.isRunning(task))

        queue.freeSpace = FreeSpace(5_000_000_000)
        observer().onAppVisible()
        queue.settle()

        assertTrue(queue.isRunning(task))
        assertEquals("There is nothing to do any more", 0, manager.size())
    }

    @Test
    fun `a phone that was full before is no news`() {
        val waiting = TaskState.WaitingForSpace(needed = 2_000_000_000)

        startApp(listOf(video(state = waiting)), freeSpace = FreeSpace(0))

        assertTrue(queue.downloader.tasks.value.needSpace)
        assertEquals(0, manager.size())
        assertTrue("It says so as long as something waits", wasServiceStarted())
    }

    @Test
    fun `the service is not started just because the app is opened`() {
        queue = TestQueue()

        observer().onAppVisible()

        assertFalse(wasServiceStarted())
    }
}
