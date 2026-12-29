package app.brokoli5191.selkie.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.settings.Memory
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.about.aboutPages
import app.brokoli5191.selkie.ui.backup.backupPages
import app.brokoli5191.selkie.ui.command.commandPages
import app.brokoli5191.selkie.ui.cookies.cookiePages
import app.brokoli5191.selkie.ui.history.historyPages
import app.brokoli5191.selkie.ui.home.homePages
import app.brokoli5191.selkie.ui.log.logPages
import app.brokoli5191.selkie.ui.onboarding.WelcomeScreen
import app.brokoli5191.selkie.ui.scene.preparePictures
import app.brokoli5191.selkie.ui.settings.behaviorPages
import app.brokoli5191.selkie.ui.settings.settingsPages
import app.brokoli5191.selkie.ui.sheet.DownloadFlow
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.screen

/** Everything in the main window. */
@Composable
fun SelkieApp(settings: Settings, sheet: SheetViewModel) {
    // Whoever comes from another phone can begin with a backup.
    var backup by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.screen)) {
        val motion = curves
        AnimatedContent(
            targetState = settings[Memory.WasWelcomed],
            transitionSpec = {
                // The first page goes the same way as all the others.
                val move = motion.defaultSpatialSpec<IntOffset>()
                val fade = motion.defaultEffectsSpec<Float>()
                slideIntoContainer(SlideDirection.Start, move) + fadeIn(fade) togetherWith
                    slideOutOfContainer(SlideDirection.Start, move) + fadeOut(fade)
            },
        ) { wasWelcomed ->
            if (wasWelcomed) {
                AppPages(sheet, backup, onBackupOpened = { backup = null })
                DownloadFlow(sheet, settings)
            } else {
                WelcomeScreen(
                    settings = settings,
                    onDone = { settings[Memory.WasWelcomed] = true },
                    onRestore = {
                        backup = it.toString()
                        settings[Memory.WasWelcomed] = true
                    },
                )
            }
        }
    }
    val resources = LocalResources.current
    LaunchedEffect(resources) { preparePictures(resources) }
}

/** @param backup a file to restore on top of the first page */
@Composable
private fun AppPages(sheet: SheetViewModel, backup: String?, onBackupOpened: () -> Unit) {
    val controller = rememberNavController()
    val navigators: Navigators =
        remember(controller, sheet) { { page -> AppNavigator(controller, page, sheet) } }
    Pages(controller, start = Route.Home) {
        homePages(navigators)
        historyPages(navigators)
        logPages(navigators)
        settingsPages(navigators)
        behaviorPages(navigators)
        cookiePages(navigators)
        commandPages(navigators)
        backupPages(navigators)
        aboutPages(navigators)
    }
    LaunchedEffect(backup) {
        if (backup != null) {
            controller.navigate(Route.Restore(backup))
            onBackupOpened()
        }
    }
}

internal class AppNavigator(
    controller: NavHostController,
    page: NavBackStackEntry,
    private val sheet: SheetViewModel,
) : PageNavigator(controller, page) {
    override fun download(links: List<String>) = ifShown { sheet.open(links) }

    override fun chooseAgain(task: Task) = ifShown { sheet.chooseAgain(task) }
}
