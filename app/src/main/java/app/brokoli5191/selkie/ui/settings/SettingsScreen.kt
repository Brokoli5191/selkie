package app.brokoli5191.selkie.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route

@Composable
fun SettingsScreen(settings: Settings, navigator: Navigator) {
    Screen(title = stringResource(R.string.settings), onBack = navigator::back) {
        group {
            row {
                ActionRow(
                    title = stringResource(R.string.look_and_feel),
                    onClick = { navigator.open(Route.Appearance) },
                    icon = R.drawable.ic_palette,
                )
            }
        }
    }
}
