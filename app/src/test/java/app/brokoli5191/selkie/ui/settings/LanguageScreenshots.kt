package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.settings.Language
import app.brokoli5191.selkie.ui.Look
import app.brokoli5191.selkie.ui.ScreenshotTest
import java.util.Locale
import org.junit.Test

class LanguageScreenshots(look: Look) : ScreenshotTest(look) {
    /** Made up, or every new translation would need new pictures. */
    private val languages =
        listOf(
                "de" to 100,
                "en-US" to 100,
                "cs" to 62,
                "es" to 74,
                "fr" to 98,
                "it" to 71,
                "pl" to 88,
                "pt-BR" to 53,
                "el" to 58,
                "uk" to 91,
                "ar" to 85,
                "hi" to 77,
                "th" to 51,
                "zh-CN" to 83,
                "ja" to 67,
                "ko" to 95,
            )
            .map { (tag, translated) -> Language(Locale.forLanguageTag(tag), translated) }

    @Test
    fun languages() {
        photograph("settings/language") {
            LanguageScreen(
                languages = languages,
                chosen = Locale.GERMAN,
                onChoose = {},
                onAndroidPage = {},
                onBack = {},
                snackbars = SnackbarHostState(),
            )
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("한국어"))
        photograph("settings/language_end")
    }
}
