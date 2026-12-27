package app.brokoli5191.selkie.ui.cookies

import androidx.navigation.NavGraphBuilder
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.ui.navigation.Navigators
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.navigation.page
import org.koin.compose.getKoin

fun NavGraphBuilder.cookiePages(navigators: Navigators) {
    page<Route.Cookies>(navigators) { CookiesPage(it) }
    page<Route.SignIn>(navigators) { navigator ->
        val koin = getKoin()
        SignInPage(
            url = url,
            onDone = {
                taskId?.let { koin.get<Downloader>().restart(it) }
                navigator.back()
            },
            onBack = navigator::back,
        )
    }
}
