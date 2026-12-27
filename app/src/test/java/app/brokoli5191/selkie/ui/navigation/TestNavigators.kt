package app.brokoli5191.selkie.ui.navigation

import androidx.navigation.NavHostController
import app.brokoli5191.selkie.download.Task

/** Stays where it is and remembers where somebody wanted to go. */
internal class RecordingNavigator : Navigator {
    val opened = mutableListOf<Route>()
    val downloads = mutableListOf<List<String>>()
    var timesBack = 0
        private set

    var timesHome = 0
        private set

    override fun open(route: Route) {
        opened += route
    }

    override fun back() {
        timesBack++
    }

    override fun home() {
        timesHome++
    }

    override fun download(links: List<String>) {
        downloads += links
    }

    override fun chooseAgain(task: Task) = error("Nobody wants to choose again")
}

/** Leads through the pages of [controller]. There is no sheet for downloads. */
internal class PagesOnly(private val controller: NavHostController) : Navigator {
    override fun open(route: Route) = controller.navigate(route)

    override fun back() {
        controller.popBackStack()
    }

    override fun home() {
        controller.popBackStack<Route.Home>(inclusive = false)
    }

    override fun download(links: List<String>) = error("Nobody asked for a download")

    override fun chooseAgain(task: Task) = error("Nobody wants to choose again")
}
