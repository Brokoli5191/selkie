package app.brokoli5191.selkie.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings, Network and Cookies lie on top of each other and have nothing but buttons. */
@RunWith(RobolectricTestRunner::class)
class PageNavigatorTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var controller: NavHostController

    @Before
    fun show() {
        compose.setContent {
            controller = rememberNavController()
            val navigators: Navigators = { PagesOnly(controller, it) }
            SelkieTheme(fakeSettings()) {
                Pages(controller, start = Route.Settings) {
                    page<Route.Settings>(navigators) { navigator ->
                        Page("Settings") {
                            Tap("Network") { navigator.open(Route.Network) }
                            Tap("About") { navigator.open(Route.About) }
                            Tap("Leave settings", navigator::back)
                        }
                    }
                    page<Route.Network>(navigators) { navigator ->
                        Page("Network") {
                            Tap("Leave network", navigator::back)
                            Tap("Cookies") { navigator.open(Route.Cookies) }
                        }
                    }
                    page<Route.Cookies>(navigators) { navigator ->
                        Page("Cookies") { Tap("Leave cookies", navigator::back) }
                    }
                    page<Route.About>(navigators) { Page("About") {} }
                }
            }
        }
    }

    @Composable
    private fun Page(name: String, buttons: @Composable () -> Unit) {
        Surface(Modifier.fillMaxSize()) {
            // Further apart than the two taps of a double tap.
            Column(verticalArrangement = Arrangement.spacedBy(120.dp)) {
                Text("Page $name")
                buttons()
            }
        }
    }

    @Composable private fun Tap(text: String, onClick: () -> Unit) = Button(onClick) { Text(text) }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    /** Both taps arrive before anything new has been drawn. */
    private fun tapAtOnce(vararg texts: String) {
        val taps = texts.map {
            val node = compose.onNodeWithText(it).fetchSemanticsNode()
            node.config.getOrNull(SemanticsActions.OnClick)!!.action!!
        }
        compose.runOnIdle { taps.forEach { it() } }
    }

    private fun assertPage(name: String) = compose.onNodeWithText("Page $name").assertIsDisplayed()

    @Test
    fun `a page can be used while it is still moving`() {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        tap("Network")
        compose.mainClock.advanceTimeBy(100)

        tap("Cookies")

        compose.mainClock.autoAdvance = true
        assertPage("Cookies")
        tap("Leave cookies")
        // Otherwise it would be a double tap.
        compose.mainClock.advanceTimeBy(300)
        tap("Leave network")
        assertPage("Settings")
    }

    @Test
    fun `a second tap does not lead two pages on`() {
        tapAtOnce("Network", "Network", "About")

        assertPage("Network")
        tap("Leave network")
        assertPage("Settings")
    }

    @Test
    fun `a second tap does not lead two pages back`() {
        tap("Network")
        tap("Cookies")

        tapAtOnce("Leave cookies", "Leave cookies")

        assertPage("Network")
    }

    // It would take the taps that are meant for the page below it.
    @Test
    fun `a page that nobody sees any more is gone`() {
        tap("Network")
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        tap("Leave network")
        compose.mainClock.advanceTimeBy(250)

        compose.onNodeWithText("Page Network").assertDoesNotExist()
        tap("About")

        compose.mainClock.autoAdvance = true
        assertPage("About")
    }

    @Test
    fun `nothing lies below the first page`() {
        tap("Leave settings")

        assertPage("Settings")
        tap("Network")
        assertPage("Network")
    }

    /** Two touches at the same place, with a [gap] in milliseconds between them. */
    private fun doubleTap(text: String, gap: Long) {
        compose.waitForIdle()
        val place = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.center
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { click(place) }
        compose.mainClock.advanceTimeBy(gap)
        compose.onRoot().performTouchInput { click(place) }
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `a double tap does not lead two pages back`() {
        tap("Network")
        tap("Cookies")

        doubleTap("Leave cookies", gap = 250)

        assertPage("Network")
    }

    @Test
    fun `a double tap does not touch the page that it has opened`() {
        doubleTap("Network", gap = 100)

        assertPage("Network")
    }
}
