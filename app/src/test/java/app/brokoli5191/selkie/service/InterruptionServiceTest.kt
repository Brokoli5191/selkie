package app.brokoli5191.selkie.service

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Application
import android.app.ApplicationExitInfo
import android.app.LocaleManager
import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.LocaleList
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.MainActivity
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.FileTaskStore
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** There is neither Koin nor MMKV in here, just as in the process of this job. */
@RunWith(RobolectricTestRunner::class)
class InterruptionServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = shadowOf(context.getSystemService<NotificationManager>())
    private val processes = shadowOf(context.getSystemService<ActivityManager>())
    private val downloading = video("Otters", TaskState.Downloading)

    private val message: Notification?
        get() = manager.allNotifications.singleOrNull()

    @Before
    fun endApp() {
        processes.setProcesses(emptyList())
    }

    private fun Notification.buttons() = actions.map { it.title.toString() }

    private fun nextActivity(): Intent = shadowOf(context as Application).nextStartedActivity

    /** @param reason one of [ApplicationExitInfo] */
    private fun runAfter(
        reason: Int,
        vararg queue: Task,
        process: String = context.packageName,
    ) {
        FileTaskStore(FileTaskStore.fileIn(context)).save(queue.asList())
        context.addExit(reason, process)
        runJob()
    }

    private fun runJob() =
        assertFalse(Robolectric.setupService(InterruptionService::class.java).onStartJob(null))

    @Test
    fun `says without a sound which download has ended and why`() {
        DownloadNotifications(context) { true }.createChannels()

        runAfter(ApplicationExitInfo.REASON_LOW_MEMORY, downloading)

        val message = message!!
        assertEquals("Interrupted: Otters", message.title)
        assertEquals("Android closed Selkie to free memory.", message.text)
        assertEquals("${message.text}\nWhat has been downloaded is not lost.", message.bigText)
        assertEquals(listOf("Resume"), message.buttons())
        val channel = manager.notificationChannels.single { it.id == message.channelId }
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        assertFalse(InterruptionService.isScheduled(context))

        message.contentIntent.send()
        assertEquals(MainActivity::class.java.name, nextActivity().component?.className)
    }

    @Test
    fun `counts only what would still go on`() {
        runAfter(
            ApplicationExitInfo.REASON_PACKAGE_UPDATED,
            downloading,
            video(state = TaskState.Queued),
            video(state = TaskState.WaitingForNetwork(TaskState.Reason.Offline)),
            video(state = TaskState.Canceled(isInterrupted = true)),
            video(state = TaskState.Failed(TestQueue.ERROR)),
        )

        assertEquals("3 downloads interrupted", message?.title)
        assertEquals("Selkie has been updated.", message?.text)
        assertEquals(listOf("Resume all"), message?.buttons())
    }

    @Test
    fun `says nothing if nothing was cut off`() {
        runJob()
        runAfter(
            ApplicationExitInfo.REASON_LOW_MEMORY,
            video(state = TaskState.Canceled(isInterrupted = true)),
        )

        assertNull(message)
    }

    @Test
    fun `whoever has ended the app does not have to hear it`() {
        runAfter(ApplicationExitInfo.REASON_USER_REQUESTED, downloading)

        assertNull(message)
    }

    // Android has a list of all processes of the app, and the last one can be that of this job.
    @Test
    fun `asks why the app has ended and not why this job has`() {
        context.addExit(ApplicationExitInfo.REASON_LOW_MEMORY)

        runAfter(
            ApplicationExitInfo.REASON_USER_REQUESTED,
            downloading,
            process = context.packageName + InterruptionService.PROCESS,
        )

        assertEquals("Android closed Selkie to free memory.", message?.text)
    }

    // The clock of the app stands still while the phone sleeps, that of Android goes on.
    @Test
    fun `looks again later if the app still lives`() {
        processes.setProcesses(
            listOf(RunningAppProcessInfo(context.packageName, 1, emptyArray())),
        )

        runAfter(ApplicationExitInfo.REASON_LOW_MEMORY, downloading)

        assertNull(message)
        assertTrue(InterruptionService.isScheduled(context))
    }

    // Others see it on the lock screen, and Android remembers it for a day.
    @Test
    fun `never says what was downloaded in Incognito`() {
        val secret = Task.Job.Media(DownloadPreferences(title = "Secret", incognito = true))

        runAfter(ApplicationExitInfo.REASON_LOW_MEMORY, downloading.copy(job = secret))

        assertEquals("Interrupted: Incognito", message?.title)
    }

    @Test
    fun `says that Selkie has crashed`() {
        File(context.noBackupFilesDir, "crash.txt").writeText("java.lang.Error")

        runAfter(ApplicationExitInfo.REASON_SIGNALED, downloading)

        assertEquals("Selkie has crashed.", message?.text)
    }

    @Test
    fun `offers what helps against saving power as long as it is missing`() {
        runAfter(ApplicationExitInfo.REASON_SIGNALED, downloading)
        assertEquals("Android closed Selkie, probably to save power.", message?.text)
        assertEquals(listOf("Resume", "Allow in the background"), message?.buttons())
        message!!.press(context)
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, nextActivity().action)

        shadowOf(context.getSystemService<PowerManager>())
            .setIgnoringBatteryOptimizations(context.packageName, true)
        runJob()
        assertEquals("Android closed Selkie.", message?.text)
        assertEquals(listOf("Resume"), message?.buttons())
    }

    @Test
    fun `says nothing without the permission`() {
        manager.setNotificationsEnabled(false)

        runAfter(ApplicationExitInfo.REASON_LOW_MEMORY, downloading)

        assertNull(message)
    }

    @Test
    fun `speaks German`() {
        context.getSystemService<LocaleManager>()!!.applicationLocales =
            LocaleList.forLanguageTags("de")

        runAfter(ApplicationExitInfo.REASON_LOW_MEMORY, downloading)
        assertEquals("Unterbrochen: Otters", message?.title)
        assertEquals(
            "Android hat Selkie beendet, weil der Arbeitsspeicher voll war.\n" +
                "Was schon geladen ist, geht nicht verloren.",
            message?.bigText,
        )
        assertEquals(listOf("Fortsetzen"), message?.buttons())

        runAfter(ApplicationExitInfo.REASON_LOW_MEMORY, downloading, video())
        assertEquals("2 Downloads unterbrochen", message?.title)
        assertEquals(listOf("Alle fortsetzen"), message?.buttons())
    }

    @Test
    fun `a scheduler that does not work stops no download`() {
        val broken =
            object : ContextWrapper(context) {
                override fun getSystemService(name: String): Any? {
                    check(name != JOB_SCHEDULER_SERVICE) { "Out of order" }
                    return super.getSystemService(name)
                }
            }

        InterruptionService.schedule(broken, InterruptionService.Lead.WhileRunning)
        InterruptionService.cancel(broken)

        assertFalse(InterruptionService.isScheduled(broken))
    }

    @Test
    fun `has a process of its own, and only Android can start it`() {
        val service = ComponentName(context, InterruptionService::class.java)

        val info = context.packageManager.getServiceInfo(service, 0)

        assertEquals(context.packageName + InterruptionService.PROCESS, info.processName)
        assertEquals(JobService.PERMISSION_BIND, info.permission)
    }
}
