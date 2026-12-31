package app.brokoli5191.selkie.service

import android.Manifest
import android.app.LocaleManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.os.LocaleList
import android.provider.Settings
import android.text.format.DateFormat
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.MainActivity
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.download.DownloadPreferences
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.WebsiteBreak
import app.brokoli5191.selkie.errors.ErrorCategory
import java.io.File
import java.time.Duration
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
class DownloadNotificationsTest {
    @get:Rule val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = shadowOf(context.getSystemService<NotificationManager>())
    private var areResultsWanted = true
    private val notifications = DownloadNotifications(context) { areResultsWanted }

    private val downloading = video("Otters", TaskState.Downloading)
    private val failed = video("Otters", TaskState.Failed(TestQueue.ERROR))

    private fun ongoing(vararg tasks: Task, progress: Map<String, Progress> = emptyMap()) =
        notifications.ongoing(tasks.asList(), progress)

    /** Without what stands above the failures. */
    private val results
        get() = manager.allNotifications.filterNot { it.isHeading }

    private val heading
        get() = manager.allNotifications.singleOrNull { it.isHeading }

    private val Notification.isHeading
        get() = flags and Notification.FLAG_GROUP_SUMMARY != 0

    @Test
    fun `only failures make a sound`() {
        notifications.createChannels()

        assertEquals(
            mapOf(
                "Running downloads" to NotificationManager.IMPORTANCE_LOW,
                "Finished downloads" to NotificationManager.IMPORTANCE_LOW,
                "Failed downloads" to NotificationManager.IMPORTANCE_DEFAULT,
            ),
            manager.notificationChannels.associate { it.name to it.importance },
        )
    }

    /** Android only gives it to an app while a window is open. */
    @Test
    fun `speaks the language of Selkie and not the one of the phone`() {
        val locales = context.getSystemService<LocaleManager>()!!
        locales.applicationLocales = LocaleList.forLanguageTags("de")

        notifications.createChannels()
        notifications.showResult(failed)
        val progress = Progress(fraction = 0.42f, bytesPerSecond = 1_500_000)
        val running = ongoing(downloading, progress = mapOf(downloading.id to progress))

        assertEquals(
            setOf("Laufende Downloads", "Fertige Downloads", "Fehlgeschlagene Downloads"),
            manager.notificationChannels.map { it.name }.toSet(),
        )
        assertEquals("Fehlgeschlagene Downloads", heading?.title)
        assertEquals("42\u00A0%, 1,5\u00A0MB/s", running.text)
        assertEquals(listOf("Abbrechen"), running.actions.map { it.title })
    }

    @Test
    fun `every notification has a channel that exists`() {
        notifications.createChannels()
        notifications.showOngoing(listOf(downloading), emptyMap())
        notifications.showResult(failed)
        notifications.showResult(video("Puffins", TaskState.Completed(emptyList())))

        val names = manager.notificationChannels.associate { it.id to it.name }
        assertEquals(
            mapOf(
                "Otters" to setOf("Running downloads", "Failed downloads"),
                "Failed downloads" to setOf("Failed downloads"),
                "Puffins" to setOf("Finished downloads"),
            ),
            manager.allNotifications.groupBy({ it.title }, { names[it.channelId] }).mapValues {
                it.value.toSet()
            },
        )
    }

    @Test
    fun `a playlist that fails is heard once`() {
        notifications.showResult(failed)
        notifications.showResult(video("Puffins", failed.state))

        val group = heading?.group
        assertEquals(listOf(group, group), results.map { it.group })
        // Only the heading can be heard, and nobody hears what changes in it later.
        assertTrue(results.all { it.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY })
        assertTrue(heading!!.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }

    @Test
    fun `the next failure is heard again as soon as nothing is left of the others`() {
        val other = video("Puffins", failed.state)
        notifications.showResult(failed)
        notifications.showResult(other)

        notifications.hideResults(listOf(failed.id))
        assertNotNull(heading)

        notifications.hideResults(listOf(other.id))
        assertNull(heading)
    }

    @Test
    fun `a failure that makes room for others takes its heading along`() {
        notifications.showResult(failed)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        repeat(20) { notifications.showResult(video("$it", TaskState.Completed(emptyList()))) }

        assertEquals(20, results.size)
        assertNull(heading)
    }

    @Test
    fun `a single download shows its name, its progress and its speed`() {
        val progress = Progress(fraction = 0.42f, bytesPerSecond = 1_500_000)

        val notification = ongoing(downloading, progress = mapOf(downloading.id to progress))

        assertEquals("Otters", notification.title)
        assertEquals("42%, 1.5\u00A0MB/s", notification.text)
        assertEquals(42, notification.percent)
    }

    @Test
    fun `several downloads share one bar`() {
        val other = video("Puffins", TaskState.Downloading)
        val unknown = video("Whales", TaskState.LookingUp)
        val progress =
            mapOf(
                downloading.id to Progress(fraction = 0.9f),
                other.id to Progress(fraction = 0.6f),
            )

        val notification = ongoing(downloading, other, unknown, progress = progress)

        assertEquals("3 downloads running", notification.title)
        assertEquals("Otters, Puffins, Whales", notification.text)
        assertEquals(50, notification.percent)
    }

    @Test
    fun `says what the downloads wait for`() {
        val offline = TaskState.WaitingForNetwork(TaskState.Reason.Offline)
        val mobile = TaskState.WaitingForNetwork(TaskState.Reason.MobileData)
        val noAnswer = TaskState.WaitingForNetwork(TaskState.Reason.NoAnswer)

        assertEquals("Waiting for internet", ongoing(video(state = offline)).title)
        assertEquals("Waiting for Wi-Fi", ongoing(video(state = mobile)).title)
        assertEquals(
            "Connection problem, trying again soon",
            ongoing(video(state = noAnswer)).title,
        )
        val login = TaskState.WaitingForNetwork(TaskState.Reason.WifiLogin)
        assertEquals("Sign in to the Wi-Fi first", ongoing(video(state = login)).title)
        assertEquals(
            "Waiting for space",
            ongoing(video(state = TaskState.WaitingForSpace(2_000)), video()).title,
        )
        // The button for mobile data belongs to this one.
        val both = ongoing(video(state = noAnswer), video(state = mobile))
        assertEquals("Waiting for Wi-Fi", both.title)
        assertEquals("Waiting", ongoing(video()).title)
    }

    @Test
    fun `says that downloads wait and why if the Wi-Fi counts as mobile data`() {
        val hotspot = TaskState.WaitingForNetwork(TaskState.Reason.MeteredWifi)
        val vpn = TaskState.WaitingForNetwork(TaskState.Reason.MeteredVpn)

        assertEquals("Waiting", ongoing(video(state = hotspot)).title)
        assertEquals("This Wi-Fi counts as mobile data", ongoing(video(state = hotspot)).text)
        assertEquals("Your VPN counts as mobile data", ongoing(video(state = vpn)).text)
        assertEquals("", ongoing(video()).text)
    }

    @Test
    fun `says until when a website needs a break, and what is missing on the phone before that`() {
        val rest = WebsiteBreak("youtube.com", until = 1_798_360_860_000)
        val lessons = Array(3) { video("Otters").copy(websiteBreak = rest) }
        fun waiting(reason: TaskState.Reason) = video(state = TaskState.WaitingForNetwork(reason))

        val notification = ongoing(*lessons, waiting(TaskState.Reason.NoAnswer))

        assertEquals("youtube.com needs a break", notification.title)
        val time = DateFormat.getTimeFormat(context).format(Date(rest.until))
        assertEquals("Selkie tries again at $time.", notification.text)
        assertEquals(
            "Waiting for Wi-Fi",
            ongoing(*lessons, waiting(TaskState.Reason.MobileData)).title,
        )
        // Something goes on elsewhere, or somebody has gone first.
        assertEquals("Otters", ongoing(*lessons, downloading).title)
    }

    @Test
    fun `falls back to the link until the name is known`() {
        val task = downloading.copy(job = video().job)

        assertEquals(task.url.removePrefix("https://"), ongoing(task).title)
        assertEquals("Found", ongoing(task.copy(info = MediaInfo(title = "Found"))).title)
    }

    // Others see it on the lock screen, and Android remembers it for a day.
    @Test
    fun `a private download does not say its name`() {
        val preferences = DownloadPreferences(incognito = true)
        val task = downloading.copy(job = Task.Job.Media(preferences))
        val command = Task.Job.Command(CommandTemplate(1, "Otters", "-x"), incognito = true)

        notifications.showResult(task.copy(state = TaskState.Completed(emptyList())))

        assertEquals("Incognito", manager.allNotifications.single().title)
        assertEquals("Incognito", ongoing(task).title)
        assertEquals("Incognito", ongoing(task, task.copy(id = "2", job = command)).text)
    }

    @Test
    fun `a command is shown under its own name`() {
        val template = CommandTemplate(id = 1, name = "Best audio", template = "-x")
        val task = downloading.copy(job = Task.Job.Command(template))

        assertEquals("Best audio", ongoing(task).title)
    }

    @Test
    fun `the running notification is fit for the status bar of Android 16`() {
        assertTrue(ongoing(downloading).hasPromotableCharacteristics())
    }

    @Test
    fun `the app may ask for a place in the status bar`() {
        val permissions =
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
                .orEmpty()

        assertTrue(Manifest.permission.POST_PROMOTED_NOTIFICATIONS in permissions)
    }

    @Test
    fun `every finished download gets its own notification`() {
        notifications.showResult(video("Otters", TaskState.Completed(emptyList())))
        notifications.showResult(video("Puffins", TaskState.Completed(emptyList())))

        assertEquals(setOf("Otters", "Puffins"), manager.allNotifications.map { it.title }.toSet())
    }

    @Test
    fun `a finished download opens its file`() {
        val file = File(Environment.getExternalStorageDirectory(), "otters.mp4")
        file.writeText("video")

        notifications.showResult(video(state = TaskState.Completed(listOf(file.path))))

        val intent = shadowOf(manager.allNotifications.single().contentIntent).savedIntent
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("content", intent.data?.scheme)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun `a file that is gone opens the app instead`() {
        notifications.showResult(video(state = TaskState.Completed(listOf("/gone.mp4"))))

        val intent = shadowOf(manager.allNotifications.single().contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, intent.component?.className)
    }

    @Test
    fun `the buttons of two failed downloads do not get mixed up`() {
        val other = video("Puffins", TaskState.Failed(TestQueue.ERROR))

        notifications.showResult(failed)
        notifications.showResult(other)

        val (first, second) =
            results.map { shadowOf(it.actions.single().actionIntent).savedIntent.data }
        assertNotEquals(first, second)
    }

    private fun resultOf(task: Task): Notification {
        notifications.showResult(task)
        return results.single().also { notifications.hideResults(listOf(task.id)) }
    }

    private fun failed(category: ErrorCategory) =
        video("Otters", TaskState.Failed(TestQueue.ERROR.copy(category = category)))

    @Test
    fun `says what went wrong and what to do about it`() {
        val notification = resultOf(failed(ErrorCategory.StorageFull))
        assertEquals("No space left", notification.text)
        assertEquals("No space left\nFree up some space and try again.", notification.bigText)
    }

    @Test
    fun `nobody hears a sound for what is there already`() {
        notifications.createChannels()
        for (category in listOf(ErrorCategory.AlreadyInArchive, ErrorCategory.AlreadySaved)) {
            val task = failed(category)
            notifications.showResult(task)

            val channel = results.single().channelId
            assertEquals(
                "Finished downloads",
                manager.notificationChannels.single { it.id == channel }.name,
            )
            assertNull("It is no failure", heading)
            notifications.hideResults(listOf(task.id))
        }
    }

    @Test
    fun `quotes the program if nobody knows what the error means`() {
        val message = "ERROR: [TikTok] 7: Your IP address is blocked from accessing this post"
        val error = TestQueue.ERROR.copy(message = message)

        val notification = resultOf(video("Otters", TaskState.Failed(error)))

        assertEquals("Download failed", notification.text)
        assertEquals(
            "Download failed\n" +
                "yt-dlp says: “Your IP address is blocked from accessing this post”",
            notification.bigText,
        )
    }

    @Test
    fun `says nothing more if there is nothing to add`() {
        val notification = resultOf(failed(ErrorCategory.FormatUnavailable))

        assertEquals("Format not available", notification.bigText)
    }

    @Test
    fun `a notification has only the buttons that work without the app`() {
        val buttons =
            ErrorCategory.entries.associateWith {
                resultOf(failed(it)).buttons().singleOrNull()
            }

        assertEquals(
            mapOf(
                ErrorCategory.ExtractorBroken to "Update and retry",
                ErrorCategory.NotYetBegun to "Retry",
                ErrorCategory.Network to "Retry",
                ErrorCategory.NameTooLong to "Retry",
                ErrorCategory.PythonDoesNotStart to "Retry",
                ErrorCategory.Unknown to "Retry",
            ),
            buttons.filterValues { it != null },
        )
    }

    @Test
    fun `does not promise anything from an update that has not helped`() {
        val task = failed(ErrorCategory.ExtractorBroken)

        val results = listOf(task, task.copy(wasRepaired = true)).map { resultOf(it) }
        val (before, after) = results.map { it.bigText }

        assertTrue(before, "An update usually helps" in before)
        assertTrue(after, "There is no update for this yet" in after)
        assertEquals(
            listOf("Update and retry", "Retry"),
            results.map { it.buttons().single() },
        )
    }

    @Test
    fun `nobody hears about a download that was canceled`() {
        notifications.showResult(video(state = TaskState.Canceled()))

        assertEquals(0, manager.size())
    }

    @Test
    fun `without the setting only the running downloads are shown`() {
        areResultsWanted = false

        notifications.showResult(failed)
        notifications.showResult(video("Puffins", TaskState.Completed(emptyList())))
        notifications.showFullStorage()
        assertEquals(0, manager.size())

        notifications.showOngoing(listOf(downloading), emptyMap())
        assertEquals(1, manager.size())
    }

    @Test
    fun `shows nothing without the permission`() {
        manager.setNotificationsEnabled(false)

        notifications.showOngoing(listOf(downloading), emptyMap())
        notifications.showResult(failed)

        assertEquals(0, manager.size())
    }

    @Test
    fun `hiding one result leaves the others alone`() {
        val other = video("Puffins", TaskState.Failed(TestQueue.ERROR))
        notifications.showResult(failed)
        notifications.showResult(other)

        notifications.hideResults(listOf(failed.id))

        assertEquals("Puffins", results.single().title)
        assertNull(manager.getNotification(DownloadNotifications.ONGOING_ID))
    }

    private fun Notification.buttons() = actions.orEmpty().map { it.title.toString() }

    @Test
    fun `several downloads can be canceled together`() {
        val waiting = video("Puffins")

        assertEquals(listOf("Cancel"), ongoing(downloading).buttons())
        assertEquals(listOf("Cancel", "Cancel all"), ongoing(downloading, waiting).buttons())
        assertEquals(listOf("Cancel all"), ongoing(waiting, video("Whales")).buttons())
    }

    @Test
    fun `a download that waits can be canceled as well`() {
        val offline = TaskState.WaitingForNetwork(TaskState.Reason.Offline)

        assertEquals(listOf("Cancel"), ongoing(video(state = offline)).buttons())
    }

    @Test
    fun `offers mobile data as long as nothing can go on without it`() {
        val waiting = video(state = TaskState.WaitingForNetwork(TaskState.Reason.MobileData))
        val other = video(state = waiting.state)

        assertEquals(listOf("Use mobile data", "Cancel"), ongoing(waiting).buttons())
        assertEquals(listOf("Use mobile data", "Cancel all"), ongoing(waiting, other).buttons())
        assertEquals(listOf("Cancel", "Cancel all"), ongoing(waiting, downloading).buttons())

        val login = TaskState.WaitingForNetwork(TaskState.Reason.WifiLogin)
        assertEquals(listOf("Cancel"), ongoing(video(state = login)).buttons())
        val hotspot = TaskState.WaitingForNetwork(TaskState.Reason.MeteredWifi)
        assertEquals(listOf("Use it anyway", "Cancel"), ongoing(video(state = hotspot)).buttons())
    }

    @Test
    fun `shows where somebody can make room as long as nothing can go on without it`() {
        val waiting = video(state = TaskState.WaitingForSpace(2_000))

        assertEquals(listOf("Free up space", "Cancel"), ongoing(waiting).buttons())
        assertEquals(listOf("Cancel", "Cancel all"), ongoing(waiting, downloading).buttons())

        notifications.showFullStorage()
        val message = manager.allNotifications.single()
        for (notification in listOf(ongoing(waiting), message)) {
            val button = notification.actions.first { it.title == "Free up space" }
            assertEquals(
                Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
                shadowOf(button.actionIntent).savedIntent.action,
            )
        }
        assertEquals(
            MainActivity::class.java.name,
            shadowOf(message.contentIntent).savedIntent.component?.className,
        )
    }

    @Test
    fun `a recording is stopped and not canceled`() {
        val recording = downloading.copy(recording = Task.Recording.Running)
        val saving = recording.copy(recording = Task.Recording.Stopped)
        val waiting = mapOf(recording.id to Progress(Progress.Stage.Waiting))

        assertEquals("Recording", ongoing(recording).text)
        assertEquals(listOf("Stop recording"), ongoing(recording).buttons())
        assertEquals("Waiting for the stream", ongoing(recording, progress = waiting).text)
        assertEquals(listOf("Stop recording"), ongoing(recording, progress = waiting).buttons())
        assertEquals("Almost done", ongoing(saving).text)
        assertEquals(emptyList<String>(), ongoing(saving).buttons())
        // It cannot be saved before there is room, and nobody has to wait for that.
        val full = saving.copy(state = TaskState.WaitingForSpace(2_000))
        assertEquals(listOf("Free up space", "Cancel"), ongoing(full).buttons())
    }

    @Test
    fun `a recording says how long and how large it is`() {
        val recording = downloading.copy(recording = Task.Recording.Running)
        fun ongoing(vararg progress: Pair<String, Progress>) =
            ongoing(recording, progress = progress.toMap())

        val hour =
            ongoing(recording.id to Progress(secondsRecorded = 5025, bytesRecorded = 1_200_000_000))
        assertEquals("Recording, 1:23:45, 1.2\u00A0GB", hour.text)
        assertEquals("1:23:45", hour.shortCriticalText)

        // Not every program says how long it is.
        val radio =
            ongoing(recording.id to Progress(bytesPerSecond = 16_000, bytesRecorded = 12_000_000))
        assertEquals("Recording, 12\u00A0MB, 16\u00A0kB/s", radio.text)
        assertNull(radio.shortCriticalText)
    }

    @Test
    fun `says what a download does while its progress is not known`() {
        val looking = video("Otters", TaskState.LookingUp)
        val merging = Progress(Progress.Stage.Processing)
        val updating = TaskState.Updating(TestQueue.ERROR)

        assertEquals("Checking the link", ongoing(looking).text)
        assertEquals("Downloading", ongoing(downloading).text)
        assertEquals("Updating yt-dlp", ongoing(video("Otters", updating)).text)
        val processing = ongoing(downloading, progress = mapOf(downloading.id to merging))
        assertEquals("Almost done", processing.text)
        for (task in listOf(looking, downloading)) {
            val settingUp = mapOf(task.id to Progress(Progress.Stage.SettingUp))
            assertEquals("Setting up Selkie", ongoing(task, progress = settingUp).text)
        }
    }

    @Test
    fun `a post is not almost done after its first video`() {
        val between = Progress(Progress.Stage.Processing, fraction = 0.5f)

        val post = ongoing(downloading, progress = mapOf(downloading.id to between))

        assertEquals("50%", post.text)
    }

    // After 50 notifications Android ignores all others, also the one of the service.
    @Test
    fun `a long playlist leaves room for other notifications`() {
        repeat(60) { notifications.showResult(video("$it", TaskState.Completed(emptyList()))) }

        assertEquals(20, manager.size())
    }
}
