package app.brokoli5191.selkie.ui.about

import android.app.Application
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.getSystemService
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.appModule
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AboutPagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val koin = koinApplication { modules(appModule(context, scope)) }

    @Before
    fun show() {
        context.applicationInfo.nativeLibraryDir = "/data/app/selkie/lib"
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val controller = rememberNavController()
                val navigator =
                    object : Navigator {
                        override fun open(route: Route) = controller.navigate(route)

                        override fun back() {
                            controller.popBackStack()
                        }

                        override fun download(links: List<String>) = error("nobody wants this")
                    }
                KoinIsolatedContext(koin) {
                    SelkieTheme {
                        NavHost(controller, startDestination = Route.About) {
                            aboutPages(navigator)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @After
    fun tearDown() {
        koin.close()
        scope.cancel()
    }

    private fun click(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private val opened: String?
        get() = shadowOf(compose.activity).nextStartedActivity?.dataString

    // Section 1 of the specification demands these words.
    @Test
    fun `says that Selkie does not belong to Seal`() {
        compose
            .onNodeWithText(
                "Selkie is an independent fork of Seal. " +
                    "It is not affiliated with Seal or its author JunkFood02.",
            )
            .assertExists()
    }

    @Test
    fun `a tap on the version copies what a report needs`() {
        click("Version ${BuildConfig.VERSION_NAME}")

        val copied = context.getSystemService<ClipboardManager>()!!.primaryClip!!.getItemAt(0).text
        assertTrue("$copied", copied.startsWith("Selkie ${BuildConfig.VERSION_NAME}"))
        assertTrue("$copied", "yt-dlp" in copied && "Android" in copied)
    }

    @Test
    fun `everything about the project is one tap away`() {
        click("Source code")
        assertEquals("https://github.com/Brokoli5191/selkie", opened)
        click("Report a problem")
        assertEquals("https://github.com/Brokoli5191/selkie/issues", opened)
        click("License")
        assertEquals("https://github.com/Brokoli5191/selkie/blob/main/LICENSE", opened)
    }

    @Test
    fun `everybody whose work is in the app has a page to open`() {
        click("Credits")
        click("Seal")
        assertEquals("https://github.com/JunkFood02/Seal", opened)

        click("Show all ${Credits.insidePrograms.size}")
        click("dav1d")
        assertEquals("https://code.videolan.org/videolan/dav1d", opened)
        click(Credits.insidePrograms.last().name)
        assertEquals(Credits.insidePrograms.last().url, opened)
    }
}
