package app.brokoli5191.selkie.ui.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route

fun NavGraphBuilder.homePages(navigator: Navigator) {
    composable<Route.Home> { HomePage(navigator) }
}
