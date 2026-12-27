package app.brokoli5191.selkie.ui.cookies

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route

fun NavGraphBuilder.cookiePages(navigator: Navigator) {
    composable<Route.Cookies> { CookiesPage(navigator) }
    composable<Route.SignIn> { entry ->
        SignInPage(
            url = entry.toRoute<Route.SignIn>().url,
            onDone = navigator::back,
            onBack = navigator::back,
        )
    }
}
