package app.brokoli5191.selkie.ui.cookies

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import org.koin.compose.getKoin

fun NavGraphBuilder.cookiePages(navigator: Navigator) {
    composable<Route.Cookies> { CookiesPage(navigator) }
    composable<Route.SignIn> { entry ->
        val route = entry.toRoute<Route.SignIn>()
        val koin = getKoin()
        SignInPage(
            url = route.url,
            onDone = {
                route.taskId?.let { koin.get<Downloader>().restart(it) }
                navigator.back()
            },
            onBack = navigator::back,
        )
    }
}
