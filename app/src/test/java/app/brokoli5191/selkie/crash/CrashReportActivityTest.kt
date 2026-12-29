package app.brokoli5191.selkie.crash

import android.app.Application
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.getSystemService
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.MainActivity
import app.brokoli5191.selkie.service.DownloadNotifications
import app.brokoli5191.selkie.service.Interruption
import app.brokoli5191.selkie.service.InterruptionService
import app.brokoli5191.selkie.service.video
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** There is neither Koin nor MMKV in here, just as in the process of this page. */
@RunWith(RobolectricTestRunner::class)
class CrashReportActivityTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val report =
        "Selkie 1.0.0 (1000000)\nyt-dlp 2026.12.12\n\n" +
            "java.lang.Error: Oh\n\tat app.File.write(File.kt:7)\n"
    private lateinit var activity: ActivityScenario<CrashReportActivity>

    @Before
    fun crash() {
        activity = ActivityScenario.launch(CrashReportActivity.intent(app, report))
    }

    @After fun close() = activity.close()

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun nextActivity(): Intent {
        compose.waitForIdle()
        return shadowOf(app).nextStartedActivity
    }

    @Test
    fun `starts Selkie again without this page`() {
        tap("Restart Selkie")

        val intent = nextActivity()
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        val clears = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        assertEquals(clears, intent.flags and clears)
    }

    @Test
    fun `opens a form on GitHub that is filled in`() {
        tap("Report on GitHub")

        val intent = nextActivity()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("Crash: Error: Oh", intent.data?.getQueryParameter("title"))
        assertEquals(report.substringAfter("\n\n"), intent.data?.getQueryParameter("log"))
    }

    @Test
    fun `copies the report`() {
        tap("Copy report")

        compose.waitForIdle()
        val clip = app.getSystemService<ClipboardManager>()!!.primaryClip!!
        assertEquals(report, clip.getItemAt(0).text.toString())
    }

    @Test
    fun `shows the report only to those who want to see it`() {
        val line = hasText("File.kt:7", substring = true)
        compose.onNode(line).assertDoesNotExist()

        // Waiting is up to us: the window has a recomposer of its own, and the rule does not know
        // it.
        tap("Show report")
        compose.waitUntilAtLeastOneExists(line)
        // It is still there after the phone was turned.
        activity.recreate()
        compose.waitUntilAtLeastOneExists(line)

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Hide report"))
        tap("Hide report")
        compose.waitUntilDoesNotExist(line)
    }

    @Test
    fun `whoever sees it does not hear of interrupted downloads as well`() {
        InterruptionService.schedule(app, InterruptionService.Lead.WhileRunning)
        DownloadNotifications(app) { true }.showInterrupted(listOf(video()), Interruption.Crash)

        activity.recreate()

        assertFalse(InterruptionService.isScheduled(app))
        assertEquals(0, shadowOf(app.getSystemService<NotificationManager>()).size())
    }

    /** [isForCrashReport] knows it by its name, and then starts nothing that could crash again. */
    @Test
    fun `has a process of its own`() {
        val page = ComponentName(app, CrashReportActivity::class.java)

        val process = app.packageManager.getActivityInfo(page, 0).processName

        assertEquals(app.packageName + CrashReportActivity.PROCESS, process)
    }
}
