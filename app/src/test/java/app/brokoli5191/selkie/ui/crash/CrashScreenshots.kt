package app.brokoli5191.selkie.ui.crash

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Test

class CrashScreenshots(look: Look) : ScreenshotTest(look) {
    private val report =
        """
        Selkie 1.0.0 (1000000)
        yt-dlp 2026.12.12
        Android 17 (API 37), arm64-v8a, armeabi-v7a, armeabi
        samsung SM-S928B

        java.lang.IllegalStateException: Could not move [file]
        	at app.brokoli5191.selkie.storage.StagedFile.moveTo(StagedFile.kt:58)
        	at app.brokoli5191.selkie.storage.DeviceMediaLibrary.save(DeviceMediaLibrary.kt:141)
        	at app.brokoli5191.selkie.download.MediaRunner.run(MediaRunner.kt:97)
        	at kotlin.coroutines.jvm.internal.BaseContinuationImpl.resumeWith(ContinuationImpl.kt:34)
        	at kotlinx.coroutines.DispatchedTask.run(DispatchedTask.kt:98)
        Caused by: android.system.ErrnoException: rename failed: EXDEV (Cross-device link)
        	at libcore.io.Linux.rename(Native Method)
        	at android.system.Os.rename(Os.java:547)
        	... 5 more
        """
            .trimIndent()

    private fun show() = show {
        SelkieTheme(selkieColors(look.isDark)) { CrashReportScreen(report, onStartAgain = {}) }
    }

    @Test
    fun closed() {
        show()
        photograph("crash/closed")
    }

    @Test
    fun open() {
        show()
        // A finger would leave a gray spot that looks a bit different every time.
        compose.onNodeWithText("Show report").performSemanticsAction(SemanticsActions.OnClick)
        photograph("crash/open")
    }
}
