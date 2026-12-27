package app.brokoli5191.selkie.ui.home

import androidx.navigation.NavGraphBuilder
import app.brokoli5191.selkie.ui.navigation.Navigators
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page

fun NavGraphBuilder.homePages(navigators: Navigators) {
    page<Route.Home>(navigators) { HomePage(it) }
}
