package app.brokoli5191.selkie.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.navigation.compose.rememberNavController
import app.brokoli5191.selkie.QuickDownloadTest
import app.brokoli5191.selkie.service.video
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.sheet.SheetState
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.koin.mp.KoinPlatform

class AppNavigatorTest : QuickDownloadTest() {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a page that has led somewhere else cannot open the sheet any more`() {
        val sheet: SheetViewModel = KoinPlatform.getKoin().get()
        lateinit var first: Navigator
        compose.setContent {
            val controller = rememberNavController()
            val navigators: Navigators = { AppNavigator(controller, it, sheet) }
            SelkieTheme(fakeSettings()) {
                Pages(controller, start = Route.Settings) {
                    page<Route.Settings>(navigators) { first = it }
                    page<Route.About>(navigators) {}
                }
            }
        }

        // Its page is still sliding away and can be touched.
        compose.runOnIdle {
            first.open(Route.About)
            first.download(listOf("https://example.com/a"))
            first.chooseAgain(video())
        }

        assertEquals(SheetState.Step.Closed, sheet.state.value.step)
    }
}
