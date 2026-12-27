package app.brokoli5191.selkie.ui.navigation

import androidx.compose.animation.scaleOut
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
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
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
import app.brokoli5191.selkie.ui.settings.behaviorPages
import app.brokoli5191.selkie.ui.settings.settingsPages
import app.brokoli5191.selkie.ui.sheet.DownloadFlow
import app.brokoli5191.selkie.ui.sheet.SheetViewModel
import app.brokoli5191.selkie.ui.theme.screen

/** Everything in the main window. */
@Composable
fun SelkieApp(settings: Settings, sheet: SheetViewModel) {
    // Whoever comes from another phone can begin with a backup.
    var backup by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.screen)) {
        if (settings[Memory.WasWelcomed]) {
            Pages(sheet, backup, onBackupOpened = { backup = null })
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

/** @param backup a file to restore on top of the first page */
@Composable
private fun Pages(sheet: SheetViewModel, backup: String?, onBackupOpened: () -> Unit) {
    val controller = rememberNavController()
    val navigator = remember(controller, sheet) { PageNavigator(controller, sheet) }
    val motion = MaterialTheme.motionScheme
    NavHost(
        navController = controller,
        startDestination = Route.Home,
        enterTransition = { motion.openPage() },
        exitTransition = { motion.coverPage() },
        popEnterTransition = { motion.uncoverPage() },
        popExitTransition = { motion.closePage() },
        predictivePopEnterTransition = { motion.uncoverPage() },
        predictivePopExitTransition = { scaleOut(targetScale = PULLED_BACK) },
    ) {
        homePages(navigator)
        historyPages(navigator)
        logPages(navigator)
        settingsPages(navigator)
        behaviorPages(navigator)
        cookiePages(navigator)
        commandPages(navigator)
        backupPages(navigator)
        aboutPages(navigator)
    }
    LaunchedEffect(backup) {
        if (backup != null) {
            controller.navigate(Route.Restore(backup))
            onBackupOpened()
        }
    }
}

private class PageNavigator(
    private val controller: NavHostController,
    private val sheet: SheetViewModel,
) : Navigator {
    override fun open(route: Route) = ifSettled { controller.navigate(route) }

    override fun back() = ifSettled { controller.popBackStack() }

    override fun home() = ifSettled { controller.popBackStack<Route.Home>(inclusive = false) }

    /** A second tap while the page is already leaving would lead two pages on. */
    private fun ifSettled(action: () -> Unit) {
        val page = controller.currentBackStackEntry ?: return
        if (page.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) action()
    }

    override fun download(links: List<String>) = sheet.open(links)

    override fun chooseAgain(task: Task) = sheet.chooseAgain(task)
}
