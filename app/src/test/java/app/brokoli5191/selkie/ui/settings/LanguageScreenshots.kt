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
                "cs" to 12,
                "es" to 74,
                "fr" to 98,
                "it" to 11,
                "pl" to 38,
                "pt-BR" to 3,
                "el" to 8,
                "uk" to 21,
                "ar" to 45,
                "hi" to 27,
                "th" to 1,
                "zh-CN" to 83,
                "ja" to 17,
                "ko" to 5,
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
