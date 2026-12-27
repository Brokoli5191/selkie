package app.brokoli5191.selkie.ui.settings

import android.app.Application
import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.service.DownloadTileService
import app.brokoli5191.selkie.ui.fakeSettings
import app.brokoli5191.selkie.ui.navigation.PagesOnly
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import java.util.concurrent.Executor
import java.util.function.Consumer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** The page as the app connects it, with the question that Android asks about the tile. */
@Config(shadows = [FakeStatusBar::class])
@RunWith(RobolectricTestRunner::class)
class DownloadsPageTest {
    @get:Rule val compose = createComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val settings = fakeSettings()

    @Before
    fun show() {
        startKoin { modules(module { single { settings } }) }
        compose.setContent {
            val controller = rememberNavController()
            SelkieTheme(settings) {
                NavHost(controller, startDestination = Route.Downloads) {
                    behaviorPages { PagesOnly(controller, it) }
                }
            }
        }
    }

    @After fun tearDown() = stopKoin()

    private fun offerTile(answer: Int) {
        FakeStatusBar.offered = null
        FakeStatusBar.answer = answer
        compose.onNodeWithText("Add a quick settings tile").performClick()
    }

    @Test
    fun `the tile goes into the quick settings if the user agrees`() {
        offerTile(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED)

        val service = ComponentName(application, DownloadTileService::class.java)
        assertEquals(service to "Download link", FakeStatusBar.offered)
        compose.onNodeWithText("The tile is in your quick settings now.").assertIsDisplayed()
    }

    @Test
    fun `whoever refuses learns where the tile is`() {
        offerTile(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED)

        compose
            .onNodeWithText(
                "The tile was not added. You will find it when you edit your quick settings.",
            )
            .assertIsDisplayed()
    }
}

/** Answers the question about the tile instead of the user. */
@Implements(StatusBarManager::class)
class FakeStatusBar {
    @Implementation
    fun requestAddTileService(
        service: ComponentName,
        label: CharSequence,
        icon: Icon,
        executor: Executor,
        onResult: Consumer<Int>,
    ) {
        offered = service to label.toString()
        executor.execute { onResult.accept(answer) }
    }

    companion object {
        var answer = 0
        var offered: Pair<ComponentName, String>? = null
    }
}
