package app.brokoli5191.selkie

import android.Manifest
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import androidx.core.net.toUri
import app.brokoli5191.selkie.download.MediaInfo
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Memory
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowToast

/** What happens after another app has shared a link. */
class SharedLinkTest : QuickDownloadTest() {
    @Test
    fun `offers the links out of a shared text`() {
        open(share("Look: https://example.com/a and https://example.com/b"))

        assertEquals(listOf("https://example.com/a", "https://example.com/b"), offered)
    }

    @Test
    fun `offers a link that was opened`() {
        open(Intent(Intent.ACTION_VIEW, "https://example.com/a.mp4".toUri()))

        assertEquals(listOf("https://example.com/a.mp4"), offered)
    }

    @Test
    fun `closes at once if there is no link in the text`() {
        val controller = open(share("Hello"))

        assertTrue(controller.get().isFinishing)
        assertEquals(null, offered)
    }

    @Test
    fun `offers the link again if Android killed the process behind the sheet`() {
        open(share("https://example.com/a"), state = Bundle())

        assertEquals(listOf("https://example.com/a"), offered)
    }

    // The list of recent apps starts an app with the intent that it had the first time.
    @Test
    fun `does not offer again what was shared long ago`() {
        val old = share("https://example.com/a")
        old.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)

        val controller = open(old)

        assertEquals(null, offered)
        assertTrue(controller.get().isFinishing)
        assertEquals(null, ShadowToast.getLatestToast())
    }

    // The activity exists only once. If it is still open behind the other app, Android hands it the
    // second link through onNewIntent().
    @Test
    fun `offers the second link if the sheet for the first one is still open`() {
        val controller = open(share("https://example.com/a"))

        controller.newIntent(share("https://example.com/b"))

        assertEquals(listOf("https://example.com/b"), offered)
    }

    @Test
    fun `offers the second link even if the sheet for the first one is sliding out`() {
        settings[Memory.AskedForNotifications] = true
        val controller = open(share("https://example.com/a")).start().resume().visible()
        settle()
        // Otherwise the whole way out takes no time.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        viewModel!!.download()
        shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS)
        assertFalse(controller.get().isFinishing)

        controller.newIntent(share("https://example.com/b"))
        settle()

        assertEquals(listOf("https://example.com/b"), offered)
        assertFalse(controller.get().isFinishing)
        assertEquals(listOf("https://example.com/a"), queued)
    }

    @Test
    fun `hands the second link to a new window if this one is closing`() {
        val controller = open(share("https://example.com/a"))
        controller.get().finish()
        val shared = share("https://example.com/b")
        shared.clipData = ClipData.newRawUri(null, "content://example/preview.png".toUri())
        shared.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        controller.newIntent(shared)

        val next = shadowOf(controller.get()).nextStartedActivity
        assertEquals(listOf("https://example.com/a"), offered)
        assertEquals(null, next.clipData?.getItemAt(0)?.uri)
        assertEquals(0, next.flags)
        open(next)
        assertEquals(listOf("https://example.com/b"), offered)
    }

    @Test
    fun `is gone after a rotation if the sheet was sliding out`() {
        val controller = open(share("https://example.com/a"))
        viewModel!!.download()

        controller.recreate()

        assertEquals(null, offered)
        assertTrue(controller.get().isFinishing)
        assertEquals(1, queued.size)
    }

    private fun downloadAtOnce(
        link: String = "https://example.com/a",
        state: Bundle? = null,
    ): ActivityController<QuickDownloadActivity> {
        settings[Behavior.AskFirst] = false
        val controller = open(share(link), state).start().resume().visible()
        settle()
        return controller
    }

    @Test
    fun `downloads at once if the user does not want to be asked`() {
        settings[Memory.AskedForNotifications] = true

        val controller = downloadAtOnce()

        assertEquals(listOf("https://example.com/a"), queued)
        assertEquals("Download started", ShadowToast.getTextOfLatestToast())
        assertTrue(controller.get().isFinishing)
    }

    @Test
    fun `says so if the download has to wait`() {
        settings[Memory.AskedForNotifications] = true

        queue.network.value = NetworkState(isConnected = true, isMetered = true)
        downloadAtOnce()
        assertEquals("Downloads wait for Wi-Fi.", ShadowToast.getTextOfLatestToast())

        queue.network.value = NetworkState(isConnected = false, isWifi = true, wantsLogin = true)
        downloadAtOnce("https://example.com/b")
        assertEquals(
            "Downloads wait until you have signed in to the Wi-Fi.",
            ShadowToast.getTextOfLatestToast(),
        )

        queue.network.value = NetworkState.Offline
        downloadAtOnce("https://example.com/c")
        assertEquals("Waiting for internet", ShadowToast.getTextOfLatestToast())
        assertEquals(3, queued.size)
    }

    @Test
    fun `asks first if the same is on its way`() {
        settings[Memory.AskedForNotifications] = true
        downloadAtOnce()

        val again = downloadAtOnce()

        assertEquals(1, queued.size)
        assertFalse(again.get().isFinishing)
    }

    // Android shows no dialog for a window that is closing.
    @Test
    fun `asks about notifications before it closes`() {
        val activity = downloadAtOnce().get()

        val question = shadowOf(activity).lastRequestedPermission
        val permissions = question.requestedPermissions
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), permissions.asList())
        assertFalse(activity.isFinishing)

        val answers = intArrayOf(PackageManager.PERMISSION_DENIED)
        activity.onRequestPermissionsResult(question.requestCode, permissions, answers)
        settle()
        assertTrue(activity.isFinishing)
        assertEquals(1, queued.size)
    }

    @Test
    fun `the answer to that question leaves the next link alone`() {
        val controller = open(share("https://example.com/a")).start().resume().visible()
        settle()
        viewModel!!.download()
        settle()
        val activity = controller.get()
        val question = shadowOf(activity).lastRequestedPermission

        controller.newIntent(share("https://example.com/b"))
        settle()
        val answers = intArrayOf(PackageManager.PERMISSION_GRANTED)
        activity.onRequestPermissionsResult(
            question.requestCode,
            question.requestedPermissions,
            answers,
        )
        settle()

        assertEquals(listOf("https://example.com/b"), offered)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `does not download again if Android ends the process during that question`() {
        val state = Bundle()
        downloadAtOnce().pause().stop().saveInstanceState(state)

        val controller = open(share("https://example.com/a"), state)
        settle()

        assertTrue(controller.get().isFinishing)
        assertEquals(1, queued.size)
    }

    @Test
    fun `does not offer again what was started from the sheet`() {
        val state = Bundle()
        val controller = open(share("https://example.com/a")).start().resume().visible()
        settle()
        viewModel!!.download()
        settle()
        controller.pause().stop().saveInstanceState(state)

        open(share("https://example.com/a"), state)
        settle()

        assertEquals(null, offered)
    }

    // The question comes only once, and it should come when there is something to tell.
    @Test
    fun `asks nothing if a link is only kept for later`() {
        val controller = open(share("https://example.com/a")).start().resume().visible()
        settle()

        viewModel!!.saveForLater()
        settle()

        assertTrue(controller.get().isFinishing)
        assertEquals(null, shadowOf(controller.get()).lastRequestedPermission)
        assertFalse(settings[Memory.AskedForNotifications])
    }

    @Test
    fun `opens the sheet nevertheless if the file is there already`() {
        settings[Behavior.AskFirst] = false
        val file = File(application.cacheDir, "Otters.mp4").apply { writeText("a") }
        val link = "https://example.com/a"
        val info = MediaInfo(webpageUrl = link, duration = 5)
        queue.scope.launch { history.add(info, listOf(file.path), link, taskId = "") }
        queue.settle()

        val controller = open(share(link))
        queue.settle()

        assertTrue(queued.isEmpty())
        assertFalse(controller.get().isFinishing)
        assertEquals(listOf(link), offered)
        assertEquals(null, ShadowToast.getLatestToast())
    }

    @Test
    fun `asks before it downloads unless the user wants something else`() {
        val controller = open(share("https://example.com/a"))
        queue.settle()

        assertTrue(queued.isEmpty())
        assertFalse(controller.get().isFinishing)
    }

    // Two entries with the same name in the list of apps would only confuse.
    @Test
    fun `there is one entry for shared links and it has the name of the app`() {
        val packages = application.packageManager
        val entries =
            packages.queryIntentActivities(share("https://example.com/a"), 0).filter {
                it.activityInfo.packageName == application.packageName
            }

        val activity = entries.single().activityInfo
        assertEquals(QuickDownloadActivity::class.java.name, activity.name)
        assertEquals(
            application.getString(R.string.app_name),
            activity.loadLabel(packages).toString(),
        )
    }

    // A transparent page that stays in the task of the app would bring the whole app to the front.
    @Test
    fun `the sheet is not part of the app's own task`() {
        val packages = application.packageManager
        fun taskOf(activity: Class<*>) =
            packages
                .getActivityInfo(
                    ComponentName(application, activity),
                    PackageManager.GET_META_DATA,
                )
                .taskAffinity

        assertFalse(taskOf(QuickDownloadActivity::class.java) == taskOf(MainActivity::class.java))
    }
}
