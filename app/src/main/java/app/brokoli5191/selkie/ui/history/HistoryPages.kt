package app.brokoli5191.selkie.ui.history

import androidx.navigation.NavGraphBuilder
import app.brokoli5191.selkie.ui.navigation.Navigators
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page

fun NavGraphBuilder.historyPages(navigators: Navigators) {
    page<Route.History>(navigators) { HistoryPage(it) }
}
