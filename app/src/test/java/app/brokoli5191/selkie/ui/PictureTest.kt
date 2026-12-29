package app.brokoli5191.selkie.ui

import android.graphics.Insets
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.printToString
import androidx.core.view.children
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.InternalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.github.takahirom.roborazzi.fetchRobolectricWindowRoots
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/** Shows a screen as it is on a phone, takes a picture and compares it with the stored one. */
abstract class PictureTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @OptIn(DelicateCoilApi::class)
    @Before
    fun loadSamplePictures() {
        SingletonImageLoader.setUnsafe(sampleImageLoader(compose.activity))
    }

    protected fun show(content: @Composable () -> Unit) {
        compose.activityRule.scenario.onActivity { activity ->
            activity.enableEdgeToEdge()
            activity.window.decorView.showSystemBars()
            activity.setContent { content() }
        }
        compose.waitForIdle()
    }

    /**
     * Takes a picture of what is in view now, with everything that lies on top of it.
     *
     * @param path of the picture, beginning at the folder of this module
     * @param scale how large it is, compared with the screen
     * @param isDrawnAnew not for a window that lost its background. Nothing clears it, so what is
     *   half transparent would lie there twice
     */
    @OptIn(ExperimentalRoborazziApi::class)
    protected fun takePicture(
        path: String,
        scale: Double = 2.0 / 3,
        isDrawnAnew: Boolean = true,
    ) {
        val options =
            RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = scale))
        compose.waitForIdle()
        if (isDrawnAnew) drawEverythingAnew()
        val time = compose.mainClock.currentTime
        try {
            captureScreenRoboImage(filePath = path, roborazziOptions = options)
        } catch (different: AssertionError) {
            println("$path was taken after $time ms. This is what it should show:")
            println(compose.onAllNodes(isRoot()).printToString(maxDepth = Int.MAX_VALUE))
            // If this one is right, the page was not ready for the first one.
            drawEverythingAnew()
            runCatching {
                captureScreenRoboImage(
                    filePath = path.replace(".png", ".again.png"),
                    roborazziOptions = options,
                )
            }
            throw different
        }
    }
}

/**
 * A picture shows what was drawn last. On the computers of GitHub, the last change of one page was
 * missing there, although the page itself had it.
 */
@OptIn(InternalRoborazziApi::class)
private fun drawEverythingAnew() {
    for (window in fetchRobolectricWindowRoots()) window.decorView.drawAnew()
}

private fun View.drawAnew() {
    invalidate()
    if (this is ViewRootForTest) invalidateDescendants()
    if (this is ViewGroup) for (view in children) view.drawAnew()
}

/** It has to be there before the activity starts, so this rule needs an order below that one. */
class PhoneLanguage(private val qualifiers: String) : ExternalResource() {
    override fun before() = RuntimeEnvironment.setQualifiers(qualifiers)
}

/**
 * Has to be there before the activity starts as well. Otherwise Robolectric starts the activity
 * anew and tidies up the whole memory for every single picture.
 */
class LetterSize(private val scale: Float) : ExternalResource() {
    override fun before() = RuntimeEnvironment.setFontScale(scale)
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
