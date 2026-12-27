package app.brokoli5191.selkie.ui.command

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route

fun NavGraphBuilder.commandPages(navigator: Navigator) {
    composable<Route.Commands> { CommandsPage(navigator) }
    composable<Route.Template> { TemplatePage(it.toRoute<Route.Template>().id, navigator) }
}
