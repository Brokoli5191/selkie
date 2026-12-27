package app.brokoli5191.selkie.ui.about

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.crash.Reports
import app.brokoli5191.selkie.ui.component.OtherApps
import app.brokoli5191.selkie.ui.component.rememberOtherApps
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Navigators
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page
import app.brokoli5191.selkie.util.ProjectLinks
import org.koin.compose.koinInject

fun NavGraphBuilder.aboutPages(navigators: Navigators) {
    page<Route.About>(navigators) { AboutPage(it) }
    page<Route.Credits>(navigators) { CreditsPage(it) }
}

@Composable
private fun AboutPage(navigator: Navigator, reports: Reports = koinInject()) {
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    val actions = remember(navigator, reports, apps) { Actions(navigator, reports, apps) }
    AboutScreen(BuildConfig.VERSION_NAME, actions, snackbars)
}

@Composable
private fun CreditsPage(navigator: Navigator) {
    val snackbars = remember { SnackbarHostState() }
    val apps = rememberOtherApps(snackbars)
    CreditsScreen(onBack = navigator::back, onOpen = apps::openPage, snackbars = snackbars)
}

private class Actions(
    private val navigator: Navigator,
    private val reports: Reports,
    private val apps: OtherApps,
) : AboutActions {
    override fun back() = navigator.back()

    override fun copyVersions() = apps.copy(reports.versions(), R.string.info_copied)

    override fun openSourceCode() = apps.openPage(ProjectLinks.REPOSITORY)

    override fun reportProblem() = apps.openPage(ProjectLinks.ISSUES)

    override fun openLicense() = apps.openPage(ProjectLinks.LICENSE)

    override fun openCredits() = navigator.open(Route.Credits)
}
