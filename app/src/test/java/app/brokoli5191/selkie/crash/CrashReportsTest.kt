package app.brokoli5191.selkie.crash

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Application
import android.os.Process
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.MainActivity
import org.junit.After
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

@RunWith(RobolectricTestRunner::class)
class CrashReportsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val error = IllegalStateException("Oh")
    private val handler = Thread.getDefaultUncaughtExceptionHandler()
    private val leftToAndroid = mutableListOf<Throwable>()
    private var hasEnded = false

    @Before fun listen() = Thread.setDefaultUncaughtExceptionHandler { _, e -> leftToAndroid += e }

    @After fun stopListening() = Thread.setDefaultUncaughtExceptionHandler(handler)

    /** @param importance what Selkie is to Android in this moment */
    private fun crash(importance: Int, describe: (Throwable) -> String?) {
        val process =
            RunningAppProcessInfo(app.packageName, Process.myPid(), arrayOf(app.packageName))
        process.importance = importance
        shadowOf(app.getSystemService<ActivityManager>()).setProcesses(listOf(process))
        app.reportCrashes(end = { hasEnded = true }, describe)
        val thread = Thread.currentThread()
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(thread, error)
    }

    private fun assertTellsAboutIt() {
        val page = shadowOf(app).nextStartedActivity
        assertEquals(CrashReportActivity::class.java.name, page.component?.className)
        assertEquals("About Oh", page.getStringExtra("error_report"))
    }

    private fun assertLeftToAndroid() {
        assertEquals(listOf(error), leftToAndroid)
        assertNull(shadowOf(app).nextStartedActivity)
        assertFalse(hasEnded)
    }

    @Test
    fun `shows what has happened and ends`() {
        crash(RunningAppProcessInfo.IMPORTANCE_FOREGROUND) { "About ${it.message}" }

        assertTellsAboutIt()
        assertTrue(hasEnded)
        assertTrue(leftToAndroid.isEmpty())
        assertFalse("Once is enough", app.showKeptReport())
    }

    @Test
    fun `a crash during a download in the background is told at the next start`() {
        crash(RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE) { "About ${it.message}" }

        assertNull(shadowOf(app).nextStartedActivity)
        assertTrue(hasEnded)
        val start = Robolectric.buildActivity(MainActivity::class.java).create().get()
        assertTrue(start.isFinishing)
        assertTellsAboutIt()
        assertFalse("Once is enough", app.showKeptReport())
    }

    @Test
    fun `leaves it to Android if there is no report yet`() {
        crash(RunningAppProcessInfo.IMPORTANCE_FOREGROUND) { null }

        assertLeftToAndroid()
        assertFalse(app.showKeptReport())
    }

    @Test
    fun `leaves it to Android if writing the report fails too`() {
        crash(RunningAppProcessInfo.IMPORTANCE_FOREGROUND) { throw OutOfMemoryError() }

        assertLeftToAndroid()
    }
}
