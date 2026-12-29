package app.brokoli5191.selkie.ui.theme

import android.app.UiModeManager
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.ui.fakeSettings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class StartingWindowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = fakeSettings()

    @Test
    fun `Android knows which theme somebody has chosen`() {
        val modes = shadowOf(compose.activity.getSystemService<UiModeManager>())
        compose.setContent { StartingWindow(settings) }
        compose.waitForIdle()
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, modes.applicationNightMode)

        settings[Appearance.Theme] = ThemeMode.Dark
        compose.waitForIdle()
        assertEquals(UiModeManager.MODE_NIGHT_YES, modes.applicationNightMode)

        settings[Appearance.Theme] = ThemeMode.Light
        compose.waitForIdle()
        assertEquals(UiModeManager.MODE_NIGHT_NO, modes.applicationNightMode)
    }

    @Test
    fun `it has the color of a page from the first moment`() {
        for (isDark in listOf(false, true)) {
            val night =
                if (isDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            val context =
                compose.activity.createConfigurationContext(
                    Configuration(compose.activity.resources.configuration).apply {
                        uiMode = Configuration.UI_MODE_TYPE_NORMAL or night
                    },
                )
            val page =
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

            assertEquals(page.screen, Color(context.getColor(R.color.window)))
            assertEquals(
                if (isDark) Color.Black else page.screen,
                Color(context.getColor(R.color.window_pure_black)),
            )
        }
    }

    // There are no colors from the wallpaper before Android 12.
    @Test
    fun `with an older Android it has our own colors`() {
        assertEquals(selkieColors(isDark = false).screen, windowColorIn("values"))
        assertEquals(selkieColors(isDark = true).screen, windowColorIn("values-night"))
    }

    private fun windowColorIn(folder: String): Color {
        val text = File("src/main/res/$folder/colors.xml").readText()
        val color = Regex("""<color name="window">#(\w{8})<""").find(text)!!.groupValues[1]
        return Color(color.toLong(16))
    }
}
