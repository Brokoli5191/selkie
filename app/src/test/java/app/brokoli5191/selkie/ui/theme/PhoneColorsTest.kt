package app.brokoli5191.selkie.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.ui.fakeSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneColorsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val turquoise = Color(0xFF79D3ED)

    /** One UI does this if somebody chooses gray: the roles are right, the palettes are not. */
    @Suppress("DEPRECATION")
    private inner class OtherPalettes(base: Context) : ContextWrapper(base) {
        private val changed =
            object :
                Resources(
                    base.assets,
                    base.resources.displayMetrics,
                    base.resources.configuration,
                ) {
                override fun getColor(id: Int, theme: Theme?): Int {
                    val isPalette =
                        getResourceEntryName(id).contains(Regex("^system_(accent|neutral)"))
                    return if (isPalette) turquoise.toArgb() else super.getColor(id, theme)
                }
            }

        override fun getResources() = changed
    }

    @Test
    fun `the app has the colors that Android has for each role, whatever is in the palettes`() {
        val settings = fakeSettings()
        settings[Appearance.DynamicColor] = true
        val context = OtherPalettes(compose.activity)
        assertEquals(turquoise, Color(context.getColor(android.R.color.system_accent1_500)))

        val colors = mutableMapOf<Boolean, ColorScheme>()
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                for (isDark in listOf(false, true)) colors[isDark] = settings.colors(isDark)
            }
        }
        compose.waitForIdle()

        assertEquals(dynamicLightColorScheme(compose.activity).toString(), "${colors[false]}")
        assertEquals(dynamicDarkColorScheme(compose.activity).toString(), "${colors[true]}")
    }
}
