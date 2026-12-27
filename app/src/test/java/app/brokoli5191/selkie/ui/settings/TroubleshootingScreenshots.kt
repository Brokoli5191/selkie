package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.settings.Languages
import app.brokoli5191.selkie.settings.ownName
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.press
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import java.util.Locale
import org.junit.Test

class TroubleshootingScreenshots(look: Look) : ScreenshotTest(look) {

    private fun showPage(leftovers: Leftovers) = show {
        SelkieTheme(selkieColors(look.isDark)) {
            TroubleshootingScreen(
                settings = fakeSettings(),
                leftovers = leftovers,
                actions = nobody<TroubleshootingActions>(),
                snackbars = SnackbarHostState(),
            )
        }
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    @Test
    fun `something is left`() {
        showPage(Leftovers(cache = 1_240_000, unfinished = 318_000_000))
        photograph("settings/troubleshooting")
        scrollTo("Delete unfinished files")
        photograph("settings/troubleshooting_end")
        compose.onNodeWithText("Delete unfinished files").press()
        photograph("settings/troubleshooting_delete_dialog")
    }

    @Test
    fun `nothing is left`() {
        showPage(Leftovers(cache = 0, unfinished = 0))
        scrollTo("Delete unfinished files")
        photograph("settings/troubleshooting_nothing_left")
    }

    @Test
    fun languages() {
        val languages = Languages.all(compose.activity)
        photograph("settings/language") {
            LanguageScreen(
                languages = languages,
                chosen = Locale.forLanguageTag("de"),
                onChoose = {},
                onAndroidPage = {},
                onBack = {},
                snackbars = SnackbarHostState(),
            )
        }
        scrollTo(languages.last().ownName)
        photograph("settings/language_end")
    }
}
