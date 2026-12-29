package app.brokoli5191.selkie.ui.theme

import android.content.res.Configuration
import android.content.res.Configuration.UI_MODE_NIGHT_MASK
import android.content.res.Configuration.UI_MODE_NIGHT_NO
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The bars of Android have no color of their own, so their icons have to stand out from the page.
 */
@RunWith(RobolectricTestRunner::class)
class SystemBarsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var isDark by mutableStateOf(false)

    private fun show() {
        compose.setContent { SelkieTheme(selkieColors(isDark)) { SystemBars(isDark) } }
        assertIconsAre(dark = true)
    }

    private fun assertIconsAre(dark: Boolean) = compose.runOnIdle {
        val window = compose.activity.window
        val icons = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals(dark, icons.isAppearanceLightStatusBars)
        assertEquals(dark, icons.isAppearanceLightNavigationBars)
    }

    /** The open window hears of that and stays open. */
    private fun setPhoneTo(night: Int) = compose.runOnIdle {
        val now = Configuration(compose.activity.resources.configuration)
        now.uiMode = now.uiMode and UI_MODE_NIGHT_MASK.inv() or night
        compose.activity.window.decorView.dispatchConfigurationChanged(now)
    }

    @Test
    fun `the icons are as light as the theme is dark`() {
        show()

        isDark = true
        assertIconsAre(dark = false)

        isDark = false
        assertIconsAre(dark = true)
    }

    // Somebody has chosen the dark theme by day, and in the evening the phone becomes dark as well.
    @Test
    fun `the phone does not decide on the icons of a theme that somebody has chosen`() {
        show()
        isDark = true
        compose.waitForIdle()

        setPhoneTo(UI_MODE_NIGHT_YES)
        assertIconsAre(dark = false)

        setPhoneTo(UI_MODE_NIGHT_NO)
        assertIconsAre(dark = false)
    }
}
