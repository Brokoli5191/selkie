package app.brokoli5191.selkie.ui.sheet

import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.os.Build
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import app.brokoli5191.selkie.QuickDownloadTest
import app.brokoli5191.selkie.storage.FreeSpace
import app.brokoli5191.selkie.ui.FakeUser
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.koin.mp.KoinPlatform
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

class DownloadFlowTest : QuickDownloadTest() {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val version = Build.VERSION.SDK_INT

    // There is only one Android in the tests, so this one pretends to be older.
    private fun pretendToBe(version: Int) =
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", version)

    @After fun beYourself() = pretendToBe(version)

    private val user = FakeUser()
    private val window by lazy { StateRestorationTester(compose) }

    /** Opens the sheet for a link on a phone that asks whether Selkie may save files. */
    private fun openSheet() {
        pretendToBe(Build.VERSION_CODES.Q)
        val sheet: SheetViewModel = KoinPlatform.getKoin().get()
        window.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
                SelkieTheme(settings) { DownloadFlow(sheet, settings) }
            }
        }
        compose.runOnIdle { sheet.open(listOf("https://example.com/a")) }
    }

    private fun press(text: String) {
        compose.onNodeWithText(text).press()
        compose.waitForIdle()
    }

    /** What Android tells an app after each no but the last one. */
    private fun setAsksAgain(asksAgain: Boolean) =
        shadowOf(application.packageManager)
            .setShouldShowRequestPermissionRationale(WRITE_EXTERNAL_STORAGE, asksAgain)

    @Test
    fun `whoever has said no can think again`() {
        user.saysYes = false
        setAsksAgain(true)
        openSheet()
        press("Download")
        compose.onNodeWithText("Selkie is not allowed to save files.").assertExists()

        user.saysYes = true
        press("Allow")

        compose.onNodeWithText("Selkie is not allowed to save files.").assertDoesNotExist()
        press("Download")
        queue.settle()
        assertEquals(listOf("https://example.com/a"), queued)
    }

    @Test
    fun `everything leads to the settings when Android does not ask any more`() {
        user.saysYes = false
        openSheet()
        press("Download")
        assertNull(shadowOf(application).nextStartedActivity)

        for (button in listOf("Open settings", "Download")) {
            press(button)
            val place = shadowOf(application).nextStartedActivity
            assertEquals(ACTION_APPLICATION_DETAILS_SETTINGS, place?.action)
        }
        assertEquals("Nobody would have seen another question", 1, user.questions.size)
    }

    @Test
    fun `downloads although the phone was turned while Android asked to save files`() {
        user.isThinking = true
        openSheet()
        press("Download")

        window.emulateSavedInstanceStateRestore()
        compose.runOnIdle { user.answer() }
        queue.settle()

        assertEquals(listOf("https://example.com/a"), queued)
    }

    @Test
    fun `whoever comes back may have made room`() {
        queue.freeSpace = FreeSpace(5_000)
        val sheet: SheetViewModel = KoinPlatform.getKoin().get()
        compose.setContent { SelkieTheme(settings) { DownloadFlow(sheet, settings) } }
        compose.runOnIdle { sheet.open(listOf("https://example.com/a")) }
        compose.waitForIdle()
        settle()
        assertEquals(FreeSpace(5_000), sheet.freeSpace.value)

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        queue.freeSpace = FreeSpace(9_000)
        settle()
        assertEquals(FreeSpace(5_000), sheet.freeSpace.value)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()

        assertEquals(FreeSpace(9_000), sheet.freeSpace.value)
    }
}
