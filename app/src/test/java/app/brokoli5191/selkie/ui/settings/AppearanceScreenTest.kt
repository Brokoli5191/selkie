package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.ColorStyle
import app.brokoli5191.selkie.settings.SeedColor
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppearanceScreenTest {
    @get:Rule val compose = createComposeRule()

    private val settings = fakeSettings()
    private var languageOpened = 0

    @Before
    fun show() {
        compose.setContent {
            SelkieTheme(settings) {
                AppearanceScreen(settings, onBack = {}, onLanguage = { languageOpened++ })
            }
        }
    }

    private fun scrollTo(text: String) =
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    @Test
    fun `a tap on a theme changes it`() {
        compose.onNodeWithText("Dark").performClick().assertIsOn()

        assertEquals(ThemeMode.Dark, settings[Appearance.Theme])
    }

    @Test
    fun `own colors can be chosen when dynamic color is off`() {
        compose.onNodeWithText("Color style").assertDoesNotExist()
        compose.onNodeWithText("Colors from your wallpaper").performClick()
        assertFalse(settings[Appearance.DynamicColor])

        scrollTo("Contrast")
        compose.onNodeWithContentDescription("Amber").performClick().assertIsSelected()
        assertEquals(SeedColor.Amber, settings[Appearance.Seed])
    }

    @Test
    fun `gray needs no color`() {
        settings[Appearance.DynamicColor] = false
        compose.waitForIdle()
        compose
            .onNode(hasScrollToNodeAction())
            .performScrollToNode(hasContentDescription("Moss green"))

        settings[Appearance.Style] = ColorStyle.Gray
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Moss green").assertDoesNotExist()
    }

    @Test
    fun `the language can be reached from here`() {
        scrollTo("Language")
        compose.onNodeWithText("Language").performClick()

        assertEquals(1, languageOpened)
    }
}
