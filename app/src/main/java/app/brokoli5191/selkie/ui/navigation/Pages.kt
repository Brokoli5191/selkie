package app.brokoli5191.selkie.ui.navigation

import androidx.compose.animation.scaleOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute

/** Each page has a navigator of its own. */
typealias Navigators = (NavBackStackEntry) -> Navigator

/** Shows the current page of the [controller]. */
@Composable
internal fun Pages(
    controller: NavHostController,
    start: Route,
    pages: NavGraphBuilder.() -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val reading = LocalLayoutDirection.current
    NavHost(
        navController = controller,
        startDestination = start,
        modifier = Modifier.onePageForEachDoubleTap(controller),
        enterTransition = { motion.openPage(reading) },
        exitTransition = { motion.coverPage() },
        popEnterTransition = { motion.uncoverPage() },
        popExitTransition = { motion.closePage(reading) },
        predictivePopEnterTransition = { motion.uncoverPage() },
        predictivePopExitTransition = { scaleOut(targetScale = PULLED_BACK) },
        builder = pages,
    )
}

/** Adds the page for a route, which is the receiver of the [content]. */
internal inline fun <reified T : Route> NavGraphBuilder.page(
    noinline navigators: Navigators,
    noinline content: @Composable T.(Navigator) -> Unit,
) {
    composable<T> { page ->
        val route = remember(page) { page.toRoute<T>() }
        route.content(remember(page) { navigators(page) })
    }
}
