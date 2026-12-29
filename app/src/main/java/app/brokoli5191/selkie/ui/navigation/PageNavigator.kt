package app.brokoli5191.selkie.ui.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/**
 * Leads from one [page] to the others. It knows nothing about downloads.
 *
 * A page that has led to another one can still be touched until it has disappeared. A second tap on
 * it must not lead two pages on, so nothing happens then.
 */
internal abstract class PageNavigator(
    private val controller: NavHostController,
    private val page: NavBackStackEntry,
) : Navigator {
    override fun open(route: Route) = ifShown { controller.navigate(route) }

    override fun back() = ifShown {
        // Without its first page the window would be empty.
        if (controller.previousBackStackEntry != null) controller.popBackStack()
    }

    override fun home() = ifShown { controller.popBackStack<Route.Home>(inclusive = false) }

    protected fun ifShown(action: () -> Unit) {
        if (controller.currentBackStackEntry?.id == page.id) action()
    }
}
