package app.brokoli5191.selkie.ui.command

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route

/** Stays where it is and remembers where somebody wanted to go. */
internal class RecordingNavigator : Navigator {
    val opened = mutableListOf<Route>()
    var timesBack = 0
        private set

    override fun open(route: Route) {
        opened += route
    }

    override fun back() {
        timesBack++
    }

    override fun download(links: List<String>) = error("Nobody asked for a download")
}

internal fun ComposeTestRule.hasMessage(text: String): Boolean =
    onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
