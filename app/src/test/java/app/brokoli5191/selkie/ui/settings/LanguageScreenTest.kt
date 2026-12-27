package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.settings.Languages
import app.brokoli5191.selkie.settings.ownName
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LanguageScreenTest {
    @get:Rule val compose = createComposeRule()

    private val languages = Languages.all(ApplicationProvider.getApplicationContext())
    private var chosen by mutableStateOf<Locale?>(null)
    private var androidOpened = 0

    private fun show(hasAndroidPage: Boolean = true) = compose.setContent {
        SelkieTheme(fakeSettings()) {
            LanguageScreen(
                languages = languages,
                chosen = chosen,
                onChoose = { chosen = it },
                onAndroidPage = if (hasAndroidPage) ({ androidOpened++ }) else null,
                onBack = {},
                snackbars = SnackbarHostState(),
            )
        }
    }

    private fun row(text: String) =
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text)).let {
            compose.onNodeWithText(text)
        }

    @Test
    fun `a tap chooses a language, and Android can decide again`() {
        show()

        row("Same as Android").assertIsSelected()
        row("Deutsch").performClick().assertIsSelected()
        assertEquals("de", chosen?.toLanguageTag())
        row("Same as Android").assertIsNotSelected().performClick()
        assertNull(chosen)
    }

    @Test
    fun `the page of Android is offered if there is one`() {
        show()

        row("Open in the settings of Android").performClick()

        assertEquals(1, androidOpened)
    }

    @Test
    fun `older versions of Android have no such page`() {
        show(hasAndroidPage = false)

        compose.onNodeWithText("Open in the settings of Android").assertDoesNotExist()
    }

    @Test
    fun `every language has a name and not only a code`() {
        languages.forEach { language ->
            val name = language.ownName
            assertFalse(name, name.equals(language.toLanguageTag(), ignoreCase = true))
        }
    }

    @Test
    fun `marks what comes closest to the choice in Android`() {
        fun closestTo(tag: String) =
            languages.closestTo(Locale.forLanguageTag(tag))?.toLanguageTag()

        assertEquals("de", closestTo("de-AT"))
        assertEquals("pt-BR", closestTo("pt-BR"))
        assertEquals("zh-TW", closestTo("zh-Hant-HK"))
        assertEquals("zh-CN", closestTo("zh-Hans-SG"))
        assertNull(closestTo("tlh"))
    }
}
