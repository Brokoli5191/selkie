package app.brokoli5191.selkie.ui.command

import androidx.navigation.NavGraphBuilder
import app.brokoli5191.selkie.ui.navigation.Navigators
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page

fun NavGraphBuilder.commandPages(navigators: Navigators) {
    page<Route.Commands>(navigators) { CommandsPage(it) }
    page<Route.Template>(navigators) { TemplatePage(id, it) }
}
