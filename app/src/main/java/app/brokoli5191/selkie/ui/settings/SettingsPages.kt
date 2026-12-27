package app.brokoli5191.selkie.ui.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import org.koin.compose.koinInject

fun NavGraphBuilder.settingsPages(navigator: Navigator) {
    composable<Route.Settings> { SettingsScreen(koinInject<Settings>(), navigator) }
    composable<Route.Appearance> {
        AppearanceScreen(
            settings = koinInject<Settings>(),
            onBack = navigator::back,
            onLanguage = { navigator.open(Route.Language) },
        )
    }
}
