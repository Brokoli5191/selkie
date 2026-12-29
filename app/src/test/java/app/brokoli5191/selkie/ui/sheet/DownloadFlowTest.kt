package app.brokoli5191.selkie.ui.sheet

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.brokoli5191.selkie.QuickDownloadTest
import app.brokoli5191.selkie.ui.FakeUser
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.koin.mp.KoinPlatform
import org.robolectric.util.ReflectionHelpers

class DownloadFlowTest : QuickDownloadTest() {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val version = Build.VERSION.SDK_INT

    // There is only one Android in the tests, so this one pretends to be older.
    private fun pretendToBe(version: Int) =
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", version)

    @After fun beYourself() = pretendToBe(version)

    @Test
    fun `downloads although the phone was turned while Android asked to save files`() {
        pretendToBe(Build.VERSION_CODES.Q)
        val user = FakeUser().apply { isThinking = true }
        val sheet: SheetViewModel = KoinPlatform.getKoin().get()
        val window = StateRestorationTester(compose)
        window.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides user) {
                SelkieTheme(settings) { DownloadFlow(sheet, settings) }
            }
        }
        compose.runOnIdle { sheet.open(listOf("https://example.com/a")) }
        compose.onNodeWithText("Download").press()
        compose.waitForIdle()

        window.emulateSavedInstanceStateRestore()
        compose.runOnIdle { user.answer() }
        queue.settle()

        assertEquals(listOf("https://example.com/a"), queued)
    }
}
