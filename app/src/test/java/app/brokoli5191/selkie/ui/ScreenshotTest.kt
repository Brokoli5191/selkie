package app.brokoli5191.selkie.ui

import androidx.compose.runtime.Composable
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** How a screen is photographed. */
enum class Look(val isDark: Boolean = false, val fontScale: Float = 1f) {
    Light,
    Dark(isDark = true),
    LargeFont(fontScale = 2f),
}

/** Takes a picture of a screen in every [Look]. */
@RunWith(ParameterizedRobolectricTestRunner::class)
abstract class ScreenshotTest(protected val look: Look) : PictureTest() {
    @Before fun setFontSize() = RuntimeEnvironment.setFontScale(look.fontScale)

    /** Shows [content] in the colors of Selkie and takes a picture of it. */
    protected fun photograph(name: String, content: @Composable () -> Unit) {
        show { SelkieTheme(selkieColors(look.isDark), content = content) }
        photograph(name)
    }

    /** Takes a picture of what is in view now, with everything that lies on top of it. */
    protected fun photograph(name: String) {
        takePicture(
            "src/test/screenshots/$name.${look.name.replaceFirstChar(Char::lowercase)}.png",
        )
        // The shapes are the same in every look.
        if (look == Look.Light) compose.assertLightHasNoCorners()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks(): List<Look> = Look.entries
    }
}
