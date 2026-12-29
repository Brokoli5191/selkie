package app.brokoli5191.selkie.ui.onboarding

import android.Manifest
import android.app.Application
import android.os.PowerManager
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.DownloadKind
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.sheet.Answer
import app.brokoli5191.selkie.ui.sheet.SheetActions
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetSteps
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class WelcomeScreenshots(look: Look) : ScreenshotTest(look) {
    private fun allowEverything() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.getSystemService<PowerManager>())
            .setIgnoringBatteryOptimizations(app.packageName, true)
    }

    private fun layPhoneOnItsSide() {
        RuntimeEnvironment.setQualifiers("+w640dp-h360dp-land")
        compose.activityRule.scenario.recreate()
    }

    private val settings = fakeSettings()

    private fun welcome(name: String) =
        photograph("welcome/$name") { WelcomeScreen(settings, onDone = {}, onRestore = {}) }

    @Test fun nothing() = welcome("nothing")

    @Test
    fun everything() {
        allowEverything()
        settings[Formats.Video] = VideoFormat.Compatible
        welcome("everything")
    }

    @Test
    fun nothingLow() {
        layPhoneOnItsSide()
        welcome("nothingLow")
    }

    @Test
    fun everythingLow() {
        allowEverything()
        layPhoneOnItsSide()
        show {
            SelkieTheme(selkieColors(look.isDark)) {
                WelcomeScreen(settings, onDone = {}, onRestore = {})
            }
        }
        // Large text leaves room for one column only, and the permissions are at the end of it.
        if (look == Look.LargeFont) {
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(6)
        }
        photograph("welcome/everythingLow")
    }

    /** Somebody shares a link before the programs are unpacked. */
    @Test
    fun settingUp() =
        photograph("welcome/settingUp") {
            Sheet(onClosed = {}) {
                SheetSteps(
                    state =
                        SheetState(
                            step = SheetState.Step.Options,
                            links = listOf("https://www.example.com/watch?v=8nqXHkfQ2zU"),
                            kind = DownloadKind.Video,
                            answer = Answer.Loading,
                        ),
                    settings = fakeSettings(),
                    templates = emptyList(),
                    willFit = false,
                    isStorageClosed = false,
                    actions = nobody<SheetActions>(),
                    isSettingUp = true,
                )
            }
        }
}
