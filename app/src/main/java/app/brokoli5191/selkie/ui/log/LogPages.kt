package app.brokoli5191.selkie.ui.log

import androidx.navigation.NavGraphBuilder
import app.brokoli5191.selkie.ui.navigation.Navigators
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page

fun NavGraphBuilder.logPages(navigators: Navigators) {
    page<Route.Log>(navigators) { LogPage(taskId, it) }
}
