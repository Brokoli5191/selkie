package app.brokoli5191.selkie.ui

import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import app.brokoli5191.selkie.ui.theme.selkieColors
import coil3.SingletonImageLoader
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** How a screen is photographed. */
enum class Look(val isDark: Boolean = false, val fontScale: Float = 1f) {
    Light,
    Dark(isDark = true),
    LargeFont(fontScale = 2f),
}

/** Takes a picture of a screen in every [Look] and compares it with the one in the repository. */
@RunWith(ParameterizedRobolectricTestRunner::class)
abstract class ScreenshotTest(protected val look: Look) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun loadSamplePictures() {
        SingletonImageLoader.setUnsafe(sampleImageLoader(compose.activity))
    }

    /** Shows [content] in the colors of Selkie and takes a picture of it. */
    protected fun photograph(name: String, content: @Composable () -> Unit) {
        show { SelkieTheme(selkieColors(look.isDark), content = content) }
        photograph(name)
    }

    protected fun show(content: @Composable () -> Unit) {
        RuntimeEnvironment.setFontScale(look.fontScale)
        compose.activityRule.scenario.onActivity { activity ->
            activity.enableEdgeToEdge()
            activity.window.decorView.showSystemBars()
            activity.setContent { content() }
        }
        compose.waitForIdle()
    }

    /** Takes a picture of what is in view now, with everything that lies on top of it. */
    @OptIn(ExperimentalRoborazziApi::class)
    protected fun photograph(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage(
            filePath = "$Folder/$name.${look.name.replaceFirstChar(Char::lowercase)}.png",
            roborazziOptions =
                RoborazziOptions(
                    recordOptions = RoborazziOptions.RecordOptions(resizeScale = 2.0 / 3),
                ),
        )
    }

    companion object {
        private const val Folder = "src/test/screenshots"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks(): List<Look> = Look.entries
    }
}

/** Robolectric has no bars at the top and at the bottom, so nothing would show what hides there. */
private fun View.showSystemBars() {
    fun px(dp: Int) = (dp * resources.displayMetrics.density).toInt()
    val insets =
        WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, px(28), 0, 0))
            .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, px(20)))
            .setVisible(WindowInsets.Type.systemBars(), true)
            .build()
    setOnApplyWindowInsetsListener { _, _ -> insets }
    requestApplyInsets()
}
