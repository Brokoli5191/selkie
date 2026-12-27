package app.brokoli5191.selkie.ui.log

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route

fun NavGraphBuilder.logPages(navigator: Navigator) {
    composable<Route.Log> { LogPage(it.toRoute<Route.Log>().taskId, navigator) }
}
