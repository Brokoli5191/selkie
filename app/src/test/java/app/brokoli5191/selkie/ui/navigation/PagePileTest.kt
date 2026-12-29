package app.brokoli5191.selkie.ui.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.ui.BackSwipe
import app.brokoli5191.selkie.ui.component.CardDialog
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

/** How pages move, frame by frame. Settings lies at the bottom. */
@RunWith(RobolectricTestRunner::class)
class PagePileTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var controller: NavHostController

    /** The pages that are drawn right now. */
    private val shown = mutableMapOf<String, LayoutCoordinates>()
    private val closed = mutableListOf<String>()
    private var timesHeard by mutableIntStateOf(0)

    /** Belongs to the page Network and has a window of its own. */
    private var above: @Composable () -> Unit = {}

    private val width: Int
        get() = compose.activity.window.decorView.width

    /** Where a page is, as a part of the width of the window. */
    private fun placeOf(page: String): Float = shown.getValue(page).positionInRoot().x / width

    @Composable
    private fun Page(name: String) {
        DisposableEffect(Unit) { onDispose { shown.remove(name) } }
        viewModel { Memory(onClosed = { closed += name }) }
        var taps by rememberSaveable { mutableIntStateOf(0) }
        Column(Modifier.fillMaxSize().onPlaced { shown[name] = it }) {
            Text("Page $name")
            Text("$taps taps on $name", Modifier.clickable { taps++ })
        }
    }

    private class Memory(private val onClosed: () -> Unit) : ViewModel() {
        override fun onCleared() = onClosed()
    }

    @Composable
    private fun Window(
        animations: AnimationLevel = AnimationLevel.Full,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        controller = rememberNavController()
        val navigators: Navigators = { PagesOnly(controller, it) }
        SelkieTheme(fakeSettings().apply { this[Appearance.Animations] = animations }) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Pages(controller, start = Route.Settings) {
                    page<Route.Settings>(navigators) {
                        BackHandler { timesHeard++ }
                        Page("Settings")
                    }
                    page<Route.Network>(navigators) {
                        Page("Network")
                        above()
                    }
                    page<Route.Cookies>(navigators) { Page("Cookies") }
                }
            }
        }
    }

    private fun show(
        animations: AnimationLevel = AnimationLevel.Full,
        direction: LayoutDirection = LayoutDirection.Ltr,
        vararg pages: Route,
    ) {
        compose.setContent { Window(animations, direction) }
        pages.forEach(::open)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun open(page: Route) = compose.runOnIdle { controller.navigate(page) }

    private fun back() = compose.runOnUiThread {
        compose.activity.onBackPressedDispatcher.onBackPressed()
    }

    /** What [look] sees in each frame, until all is quiet. */
    private fun <T> watch(look: () -> T): List<T> =
        List(60) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            look()
        }

    /** @param places one for each frame. The last digits of a number do not count. */
    private fun assertGoesOut(places: List<Float>) =
        assertTrue("$places", places.zipWithNext { a, b -> b - a }.all { it > -0.0001f })

    private fun assertOnly(page: String) {
        assertEquals(setOf(page), shown.keys)
        assertEquals(0f, placeOf(page), 0f)
        compose.onNodeWithText("Page $page").assertIsDisplayed()
    }

    @Test
    fun `a new page comes in from the side and stops at its place`() {
        show()

        compose.runOnUiThread { controller.navigate(Route.Network) }
        val way = watch { shown["Network"]?.let { placeOf("Network") } }.filterNotNull()

        assertEquals(1f, way.first(), 0f)
        val arrival = way.indexOfFirst { it <= 0f }
        assertTrue("$way", arrival in 12..24)
        // It never goes too far and has to come back.
        assertEquals("$way", 0f, way.min(), 0f)
        assertGoesOut(way.reversed())
        // Quick at first, gentle at the end.
        assertTrue("$way", way[arrival / 2] < 0.4f)
        assertOnly("Network")
    }

    @Test
    fun `a page that somebody leaves goes to where it came from`() {
        show(pages = arrayOf(Route.Network))

        back()
        val way = watch { shown["Network"]?.let { placeOf("Network") } to placeOf("Settings") }

        val network = way.mapNotNull { it.first }
        assertGoesOut(network)
        assertTrue("$network", network.size in 12..24 && network.last() > 0.9f)
        // The page below comes along from the other side.
        val settings = way.map { it.second }
        assertGoesOut(settings)
        assertEquals(-0.25f, settings.first(), 0.01f)
        assertOnly("Settings")
    }

    @Test
    fun `where people read from right to left everything is on the other side`() {
        show(direction = LayoutDirection.Rtl, pages = arrayOf(Route.Network))

        back()
        val way = watch { shown["Network"]?.let { placeOf("Network") } }.filterNotNull()

        assertGoesOut(way.map { -it })
        assertTrue("$way", way.last() < -0.9f)
        assertOnly("Settings")
    }

    /**
     * The corners of a page are round while it moves, and the page below is not at its place yet.
     */
    private fun assertHasNoHoles(direction: LayoutDirection) {
        val behind = Color.Magenta
        compose.setContent { Box(Modifier.background(behind)) { Window(direction = direction) } }
        open(Route.Network)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        back()
        val holes = watch {
            val picture = compose.onRoot().captureToImage().toPixelMap()
            (0 until picture.width).count { picture[it, 0] == behind }
        }

        assertEquals("$holes", 0, holes.max())
    }

    @Test fun `nobody sees what is behind the pages`() = assertHasNoHoles(LayoutDirection.Ltr)

    @Test
    fun `nobody sees what is behind the pages on the other side either`() =
        assertHasNoHoles(LayoutDirection.Rtl)

    @Test
    fun `a page follows the finger`() {
        show(pages = arrayOf(Route.Network))

        val swipe = BackSwipe(compose)
        for (progress in listOf(0.1f, 0.5f, 0.3f)) {
            swipe.moveTo(progress)

            assertEquals(progress, placeOf("Network"), 0.001f)
            assertEquals(-0.25f * (1f - progress), placeOf("Settings"), 0.001f)
        }
    }

    @Test
    fun `a finger on the other side pulls into the same direction`() {
        show(pages = arrayOf(Route.Network))

        BackSwipe(compose, edge = 1).moveTo(0.4f)

        assertEquals(0.4f, placeOf("Network"), 0.001f)
    }

    @Test
    fun `a page goes on from where the finger has let go of it`() {
        show(pages = arrayOf(Route.Network))
        val swipe = BackSwipe(compose)
        swipe.moveTo(0.4f)

        swipe.letGo()
        val way = watch { shown["Network"]?.let { placeOf("Network") } }.filterNotNull()

        assertEquals(0.4f, way.first(), 0.0001f)
        // A finger that moves on does not see the page stop.
        assertTrue("$way", way[1] > 0.41f)
        assertGoesOut(way)
        assertTrue("$way", way.last() > 0.9f)
        assertEquals(listOf("Network"), closed)
        assertOnly("Settings")
    }

    @Test
    fun `a page keeps the speed that the finger has given it`() {
        fun framesAfter(swipe: BackSwipe.() -> Unit): Int {
            open(Route.Network)
            watch {}
            BackSwipe(compose).apply(swipe).letGo()
            return watch { "Network" in shown }.count { it }
        }
        show()

        val afterFling = framesAfter { moveTo(0.3f, frames = 3) }
        val afterCreeping = framesAfter { moveTo(0.3f, frames = 60) }

        assertTrue("$afterFling, $afterCreeping", afterFling <= afterCreeping - 3)
    }

    @Test
    fun `whoever changes their mind stays on the page`() {
        show(pages = arrayOf(Route.Network))
        val swipe = BackSwipe(compose)
        swipe.moveTo(0.6f)

        swipe.changeMind()
        val way = watch { placeOf("Network") }

        assertEquals(0.6f, way.first(), 0.05f)
        assertOnly("Network")
        assertEquals(emptyList<String>(), closed)
        assertEquals(
            Lifecycle.State.RESUMED,
            controller.currentBackStackEntry?.lifecycle?.currentState,
        )
        // The same finger can come back.
        BackSwipe(compose).apply { moveTo(0.2f) }.letGo()
        watch {}
        assertOnly("Settings")
    }

    @Test
    fun `a page turns around while it is still coming in`() {
        show()
        compose.runOnUiThread { controller.navigate(Route.Network) }
        repeat(8) { compose.mainClock.advanceTimeByFrame() }
        val start = placeOf("Network")

        back()
        val way = watch { shown["Network"]?.let { placeOf("Network") } }.filterNotNull()

        assertTrue("$start", start in 0.2f..0.8f)
        // It has to slow down first, and it does not jump.
        assertTrue("$way", way.first() < start)
        assertTrue("$way", way.zipWithNext { a, b -> b - a }.all { it in -0.15f..0.15f })
        assertOnly("Settings")
    }

    @Test
    fun `only one page moves when somebody goes back to the first one`() {
        show(pages = arrayOf(Route.Network, Route.Cookies))

        compose.runOnUiThread { controller.popBackStack<Route.Settings>(inclusive = false) }
        val seen = watch { shown.keys.toSet() }

        assertEquals(
            setOf(setOf("Settings", "Cookies"), setOf("Settings")),
            seen.toSet() - setOf(setOf("Cookies")),
        )
        assertEquals(setOf("Network", "Cookies"), closed.toSet())
        assertOnly("Settings")
    }

    @Test
    fun `a page that never was on the screen leaves nothing behind`() {
        show()

        compose.runOnUiThread {
            controller.navigate(Route.Network)
            controller.popBackStack()
        }
        watch {}

        assertOnly("Settings")
        assertEquals(
            Lifecycle.State.RESUMED,
            controller.currentBackStackEntry?.lifecycle?.currentState,
        )
    }

    @Test
    fun `nothing moves if things may only fade`() {
        show(AnimationLevel.Reduced)

        compose.runOnUiThread { controller.navigate(Route.Network) }
        val coming = watch { shown["Network"]?.let { placeOf("Network") } }.filterNotNull()
        val swipe = BackSwipe(compose)
        swipe.moveTo(0.5f)

        assertEquals(setOf(0f), coming.toSet())
        assertEquals(0f, placeOf("Network"), 0f)
        assertEquals(0f, placeOf("Settings"), 0f)
        swipe.letGo()
        assertTrue(watch { "Network" in shown }.count { it } < 15)
        assertOnly("Settings")
    }

    @Test
    fun `without animations a page is there at once`() {
        show(AnimationLevel.Off)

        compose.runOnUiThread { controller.navigate(Route.Network) }
        val pages = watch { shown.keys.toSet() }

        assertTrue("$pages", pages.count { it != setOf("Network") } <= 4)
        assertOnly("Network")
        val swipe = BackSwipe(compose)
        swipe.moveTo(0.5f)
        assertOnly("Network")
        swipe.letGo()
        watch {}
        assertOnly("Settings")
    }

    @Test
    fun `a page below does not hear that somebody goes back`() {
        show(pages = arrayOf(Route.Network))
        BackSwipe(compose).apply { moveTo(0.5f) }.changeMind()
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        assertTrue("Settings" in shown)

        back()
        watch {}

        assertEquals(0, timesHeard)
        assertOnly("Settings")
        back()
        compose.waitForIdle()
        assertEquals(1, timesHeard)
    }

    @Suppress("DEPRECATION")
    private fun backInWindowAbove() = compose.runOnUiThread {
        ShadowDialog.getLatestDialog().onBackPressed()
    }

    @Test
    fun `whoever goes back closes the sheet above a page`() {
        var isOpen by mutableStateOf(true)
        above = { if (isOpen) Sheet(onClosed = { isOpen = false }) { Text("Sheet") } }
        show(pages = arrayOf(Route.Network))
        compose.onNodeWithText("Sheet").assertIsDisplayed()

        backInWindowAbove()
        watch {}

        assertFalse(isOpen)
        assertOnly("Network")
    }

    @Test
    fun `what is in a dialog above a page hears that somebody goes back`() {
        var timesHeardThere = 0
        var isOpen by mutableStateOf(true)
        above = {
            if (isOpen) {
                CardDialog("Dialog", onDismiss = { isOpen = false }) {
                    BackHandler(enabled = timesHeardThere == 0) { timesHeardThere++ }
                }
            }
        }
        show(pages = arrayOf(Route.Network))

        backInWindowAbove()

        assertEquals(1, timesHeardThere)
        assertTrue(isOpen)
        assertOnly("Network")
    }

    @Test
    fun `only the page at the top is in use`() {
        fun states() = controller.currentBackStack.value.drop(1).map { it.lifecycle.currentState }
        show()
        assertEquals(listOf(Lifecycle.State.RESUMED), states())

        compose.runOnUiThread { controller.navigate(Route.Network) }
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        assertEquals(Lifecycle.State.STARTED, states().last())
        watch {}
        assertEquals(listOf(Lifecycle.State.CREATED, Lifecycle.State.RESUMED), states())

        // What the finger uncovers has to be up to date.
        BackSwipe(compose).moveTo(0.2f)
        assertEquals(listOf(Lifecycle.State.STARTED, Lifecycle.State.STARTED), states())
    }

    @Test
    fun `a page is as somebody has left it`() {
        show()
        compose.onNodeWithText("0 taps on Settings").performClick()

        open(Route.Network)
        watch {}
        back()
        watch {}

        compose.onNodeWithText("1 taps on Settings").assertIsDisplayed()
    }

    @Test
    fun `pages are still as somebody has left them after a restart`() {
        val tester = StateRestorationTester(compose)
        tester.setContent { Window() }
        open(Route.Network)
        compose.onNodeWithText("0 taps on Network").performClick()
        open(Route.Cookies)
        compose.onNodeWithText("0 taps on Cookies").performClick()
        compose.waitForIdle()

        tester.emulateSavedInstanceStateRestore()

        assertOnly("Cookies")
        compose.onNodeWithText("1 taps on Cookies").assertIsDisplayed()
        back()
        compose.waitForIdle()
        assertOnly("Network")
        compose.onNodeWithText("1 taps on Network").assertIsDisplayed()
        assertFalse("Network" in closed)
    }
}
