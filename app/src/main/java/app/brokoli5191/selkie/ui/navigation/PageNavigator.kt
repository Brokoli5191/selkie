package app.brokoli5191.selkie.ui.navigation

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController

/** Leads through the pages of [controller]. It knows nothing about downloads. */
internal abstract class PageNavigator(private val controller: NavHostController) : Navigator {
    override fun open(route: Route) = ifSettled { controller.navigate(route) }

    override fun back() = ifSettled { controller.popBackStack() }

    override fun home() = ifSettled { controller.popBackStack<Route.Home>(inclusive = false) }

    /** A second tap while the page is already leaving would lead two pages on. */
    private fun ifSettled(action: () -> Unit) {
        val page = controller.currentBackStackEntry ?: return
        if (page.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) action()
    }
}
