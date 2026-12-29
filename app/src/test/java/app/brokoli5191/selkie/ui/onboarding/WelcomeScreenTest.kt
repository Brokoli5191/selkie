package app.brokoli5191.selkie.ui.onboarding

import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as Android
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.ui.FakeUser
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.sheet.rememberNotificationQuestion
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** The window is high enough for the whole page. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h1400dp")
class WelcomeScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val settings = fakeSettings()
    private var isDone = false
    private var backup: Uri? = null

    private val user = FakeUser()

    private fun show() = compose.setContent {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
            SelkieTheme {
                WelcomeScreen(settings, onDone = { isDone = true }, onRestore = { backup = it })
            }
        }
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun assertSays(row: String, text: String) {
        compose.onNode(hasText(row) and hasText(text, substring = true)).assertExists()
    }

    private fun nextActivity(): Intent? = shadowOf(app).nextStartedActivity

    private fun whileAway(change: () -> Unit) {
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        change()
        scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    /** There is only one Android in the tests, so this one pretends to be older. */
    private fun onAndroid(version: Int, block: () -> Unit) {
        val real = Build.VERSION.SDK_INT
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", version)
        try {
            block()
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", real)
        }
    }

    @Test
    fun `nobody has to allow anything`() {
        show()

        tap("Get started")

        assertTrue(isDone)
        assertEquals(emptyList<Any?>(), user.questions)
        assertFalse(settings[Memory.AskedForNotifications])
    }

    @Test
    fun `videos have the best quality unless somebody wants them to play everywhere`() {
        show()
        compose.onNodeWithText("Best quality").assertIsSelected()
        compose.onNodeWithText("Plays everywhere").assertIsNotSelected()

        tap("Plays everywhere")

        assertEquals(VideoFormat.Compatible, settings[Formats.Video])
        compose.onNodeWithText("Plays everywhere").assertIsSelected()
        compose.onNodeWithText("Best quality").assertIsNotSelected()
        assertFalse(isDone)
    }

    @Test
    fun `whoever comes from another phone can begin with a backup`() {
        show()

        tap("Restore a backup")

        assertEquals("content://files/1".toUri(), backup)
        assertFalse(isDone)
    }

    @Test
    fun `asks for notifications on a tap`() {
        show()
        assertSays("Notifications", "For progress and finished downloads")

        tap("Notifications")

        assertEquals(listOf(POST_NOTIFICATIONS), user.questions)
        assertSays("Notifications", "Allowed")
    }

    @Test
    fun `nobody is asked again by the first download`() {
        user.saysYes = false
        var ask: (() -> Unit)? = null
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
                WelcomeScreen(settings, onDone = {}, onRestore = {})
                ask = rememberNotificationQuestion(settings, then = { isDone = true })
            }
        }
        tap("Notifications")

        compose.runOnIdle { ask!!() }

        assertEquals(1, user.questions.size)
        assertTrue(isDone)
    }

    @Test
    fun `asks again as long as Android allows that`() {
        shadowOf(app.packageManager)
            .setShouldShowRequestPermissionRationale(POST_NOTIFICATIONS, true)
        user.saysYes = false
        show()

        tap("Notifications")
        assertSays("Notifications", "For progress and finished downloads")
        tap("Notifications")

        assertEquals(2, user.questions.size)
        assertNull(nextActivity())
    }

    @Test
    fun `leads to the settings when Android does not ask any more`() {
        user.saysYes = false
        show()
        tap("Notifications")
        assertSays("Notifications", "Turned off in Android's settings")

        tap("Notifications")

        val intent = nextActivity()!!
        assertEquals(Android.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(app.packageName, intent.getStringExtra(Android.EXTRA_APP_PACKAGE))
        assertEquals(1, user.questions.size)

        whileAway { shadowOf(app).grantPermissions(POST_NOTIFICATIONS) }
        assertSays("Notifications", "Allowed")
    }

    @Test
    fun `asks to run in the background and sees the answer`() {
        show()
        tap("Download in the background")

        val intent = nextActivity()!!
        assertEquals(Android.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, intent.action)
        assertEquals("package:${app.packageName}", intent.dataString)

        whileAway {
            shadowOf(app.getSystemService<PowerManager>())
                .setIgnoringBatteryOptimizations(app.packageName, true)
        }
        assertSays("Download in the background", "Allowed")

        // Somebody may want to take that back.
        tap("Download in the background")
        assertEquals(Android.ACTION_APPLICATION_DETAILS_SETTINGS, nextActivity()?.action)
    }

    @Test
    fun `asks for the storage only where Android wants that`() {
        show()
        compose.onNodeWithText("Save files").assertDoesNotExist()
        compose.onNodeWithText("Notifications").assertExists()
    }

    @Test
    fun `asks for the storage on Android 10`() =
        onAndroid(Build.VERSION_CODES.Q) {
            show()
            compose.onNodeWithText("Notifications").assertDoesNotExist()

            tap("Save files")

            assertEquals(listOf(WRITE_EXTERNAL_STORAGE), user.questions)
            assertSays("Save files", "Allowed")
        }
}
