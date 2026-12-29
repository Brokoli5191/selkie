package app.brokoli5191.selkie.ui.sheet

import android.Manifest
import android.app.Application
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.net.LocalNetwork
import app.brokoli5191.selkie.ui.FakeUser
import app.brokoli5191.selkie.ui.fakeSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class PermissionsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val user = FakeUser()
    private val calls = mutableListOf<String>()
    private val files = mutableListOf<String>()
    private lateinit var ask: () -> Unit
    private lateinit var storage: StorageAccess
    private lateinit var makeSpace: () -> Unit

    @Before
    fun show() = compose.setContent {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
            ask =
                rememberLocalNetworkQuestion(
                    settings = fakeSettings(stored),
                    openSettings = { calls += "settings" },
                    onAllowed = { calls += "allowed" },
                )
            storage = rememberStorageAccess { files += if (it) "allowed" else "refused" }
            makeSpace = rememberWayToSettings({ calls += "settings" }, { calls += "back" })
        }
    }

    private val stored = mutableMapOf<String, String>()
    private val version = Build.VERSION.SDK_INT

    // There is only one Android in the tests, so this one pretends to be older.
    private fun pretendToBe(version: Int) =
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", version)

    @After fun beYourself() = pretendToBe(version)

    private fun ask() = compose.runOnUiThread(ask)

    /** Android would like the app to explain what it is for, because there was a no before. */
    private fun setCanExplain(
        canExplain: Boolean,
        permission: String = LocalNetwork.PERMISSION,
    ) = shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(permission, canExplain)

    @Test
    fun `goes on if the user agrees`() {
        ask()

        assertEquals(listOf(LocalNetwork.PERMISSION), user.questions)
        assertEquals(listOf("allowed"), calls)
    }

    @Test
    fun `a no is a no`() {
        user.saysYes = false
        setCanExplain(true)

        ask()

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `leads to the settings when Android does not ask any more`() {
        user.saysYes = false
        setCanExplain(true)
        ask()

        // This is the second no, and Android counts them.
        user.isThinking = true
        ask()
        setCanExplain(false)
        user.answer()
        assertEquals(emptyList<String>(), calls)

        ask()
        user.answer()
        assertEquals(listOf("settings"), calls)
    }

    // For the app, that looks as if Android had not asked.
    @Test
    fun `leads nowhere if somebody closes the question`() {
        user.saysYes = false

        ask()

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `two taps are one question`() {
        user.isThinking = true
        ask()
        ask()
        user.answer()

        assertEquals(1, user.questions.size)
        assertEquals(listOf("allowed"), calls)
    }

    // The sheet with the button slides out first, and the phone can be turned until then.
    @Test
    fun `a window that is gone does not ask`() {
        val ask = ask
        compose.activityRule.scenario.moveToState(Lifecycle.State.DESTROYED)

        ask()

        assertEquals(emptyList<Any>(), user.questions)
    }

    @Test
    fun `saves as soon as the user agrees, also after two taps`() {
        pretendToBe(Build.VERSION_CODES.Q)
        files.clear()
        user.isThinking = true
        compose.runOnUiThread {
            storage.use { files += "first" }
            storage.use { files += "second" }
        }
        user.answer()

        assertEquals(listOf<Any>(Manifest.permission.WRITE_EXTERNAL_STORAGE), user.questions)
        assertEquals(listOf("allowed", "second"), files)
        assertFalse(storage.isDenied)
    }

    @Test
    fun `notices what has changed in the settings of Android`() {
        pretendToBe(Build.VERSION_CODES.Q)
        files.clear()
        user.saysYes = false
        compose.runOnUiThread { storage.use { files += "saved" } }
        assertEquals(listOf("refused"), files)
        assertTrue(storage.isDenied)

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        shadowOf(app).grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        assertEquals(listOf("refused", "allowed"), files)
        assertFalse(storage.isDenied)
    }

    @Test
    fun `asks about files again until Android does not any more`() {
        pretendToBe(Build.VERSION_CODES.Q)
        user.saysYes = false
        setCanExplain(true, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        fun save() = compose.runOnUiThread { storage.use { files += "saved" } }

        save()
        assertTrue(storage.isDenied && storage.canAskAgain)

        setCanExplain(false, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        save()
        assertTrue(storage.isDenied && !storage.canAskAgain)
        assertEquals(2, user.questions.size)
        assertEquals(null, shadowOf(app).nextStartedActivity)

        // Now Android would say no without a question, and nobody would see why.
        save()
        assertEquals(2, user.questions.size)
        val settings = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, settings.action)
    }

    @Test
    fun `goes on once somebody has made some space`() {
        fun comeBack() {
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        }
        comeBack()
        assertEquals("Nobody has been there", emptyList<String>(), calls)

        compose.runOnUiThread(makeSpace)
        assertEquals(listOf("settings"), calls)
        repeat(2) { comeBack() }

        assertEquals(listOf("settings", "back"), calls)
    }
}
