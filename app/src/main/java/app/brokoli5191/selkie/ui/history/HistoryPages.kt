package app.brokoli5191.selkie.ui.history

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route

fun NavGraphBuilder.historyPages(navigator: Navigator) {
    composable<Route.History> { HistoryPage(navigator) }
}
