package app.brokoli5191.selkie.ui.settings

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.robolectric.annotation.Config

// High enough that everything is there at once.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+h2400dp")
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

    @Test
    fun `a tap on a theme changes it`() {
        compose.onNodeWithText("Dark").performClick().assertIsOn()

        assertEquals(ThemeMode.Dark, settings[Appearance.Theme])
    }

    @Test
    fun `black is only for the dark`() {
        compose.onNodeWithText("Light").performClick()
        compose
            .onNode(hasText("Pure Black") and hasText("Only in the dark theme"))
            .assertIsNotEnabled()

        compose.onNodeWithText("System").performClick()
        compose.onNodeWithText("Pure Black").assertIsEnabled()
        compose.onNodeWithText("Only in the dark theme").assertDoesNotExist()
    }

    @Test
    fun `a color takes the place of those from the wallpaper`() {
        compose.onNodeWithContentDescription("Amber").assertIsNotSelected()

        compose.onNodeWithContentDescription("Amber").performClick().assertIsSelected()

        assertEquals(SeedColor.Amber, settings[Appearance.Seed])
        assertFalse(settings[Appearance.DynamicColor])
        compose.onNodeWithText("Colors from your wallpaper").assertIsOff()
    }

    @Test
    fun `a style belongs to a color of our own`() {
        compose.onNodeWithText("Color style").assertDoesNotExist()

        compose.onNodeWithText("Colors from your wallpaper").performClick()
        compose.onNodeWithContentDescription("Vivid").performClick().assertIsSelected()

        assertFalse(settings[Appearance.DynamicColor])
        assertEquals(ColorStyle.Vivid, settings[Appearance.Style])
    }

    @Test
    fun `gray has no color until somebody takes one`() {
        settings[Appearance.DynamicColor] = false
        settings[Appearance.Style] = ColorStyle.Gray
        compose.waitForIdle()
        for (color in listOf("Water blue", "Amber", "Moss green", "Brick red")) {
            compose.onNodeWithContentDescription(color).assertIsNotSelected()
        }

        compose.onNodeWithContentDescription("Moss green").performClick().assertIsSelected()

        assertEquals(SeedColor.Moss, settings[Appearance.Seed])
        assertEquals(ColorStyle.Balanced, settings[Appearance.Style])
    }

    @Test
    fun `the language can be reached from here`() {
        compose.onNodeWithText("Language").performClick()

        assertEquals(1, languageOpened)
    }
}
