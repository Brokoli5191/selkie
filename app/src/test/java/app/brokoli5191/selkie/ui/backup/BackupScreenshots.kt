package app.brokoli5191.selkie.ui.backup

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.brokoli5191.selkie.backup.BackupContent
import app.brokoli5191.selkie.backup.LooseEnds
import app.brokoli5191.selkie.backup.RestoreMode
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import okhttp3.OkHttp
import org.junit.Test

class BackupScreenshots(look: Look) : ScreenshotTest(look) {
    private fun photograph(state: BackupState, name: String) =
        photograph("backup/$name") {
            BackupScreen(fakeSettings(), state, nobody(), SnackbarHostState())
        }

    private fun photograph(
        state: RestoreState,
        name: String,
        brokenFolders: List<BrokenFolder> = emptyList(),
    ) =
        photograph("backup/$name") {
            RestoreScreen(state, brokenFolders, null, nobody(), SnackbarHostState())
        }

    private fun scrollTo(text: String) =
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    @Test fun backup() = photograph(BackupState(RestoreSamples.summary), "backup")

    @Test
    fun password() {
        photograph(BackupState(RestoreSamples.summary), "backup-lists-everything")
        scrollTo("Logins")
        compose.onNode(hasText("Logins") and hasClickAction()).press()
        val first = hasText("Password") and hasSetTextAction()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(first)
        compose.onNode(first).performTextInput("correct horse")
        val second = hasText("Repeat the password") and hasSetTextAction()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(second)
        compose.onNode(second).performTextInput("correct")
        compose.onNode(hasText("Save backup")).press()
        photograph("backup/backup-password")
    }

    @Test
    fun locked() {
        show {
            SelkieTheme(selkieColors(look.isDark)) {
                val state = RestoreState.Locked(isWrong = true)
                RestoreScreen(state, emptyList(), null, nobody(), SnackbarHostState())
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("correct horsf")
        photograph("backup/restore-locked")
    }

    @Test fun add() = photograph(RestoreSamples.ready, "restore-add")

    @Test
    fun replace() =
        photograph(RestoreSamples.replacing, "restore-replace", RestoreSamples.brokenFolders)

    @Test fun failed() = photograph(RestoreSamples.ready.copy(hasFailed = true), "restore-failed")

    @Test
    fun damaged() =
        photograph(RestoreState.Unusable(BackupContent.Problem.Damaged), "restore-damaged")

    @Test
    fun done() {
        // App Startup does this on a phone.
        OkHttp.initialize(compose.activity)
        val websites = listOf("https://www.instagram.com/", "https://x.com/")
        photograph(
            RestoreState.Done(RestoreMode.Replace, LooseEnds(websites, proxyLogin = true)),
            "restore-done",
        )
    }
}
