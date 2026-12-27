package app.brokoli5191.selkie.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Screen

@Composable
fun WelcomeScreen(settings: Settings, onDone: () -> Unit) {
    Screen(
        title = stringResource(R.string.selkie),
        mainAction = { MainButton(stringResource(R.string.start), onDone) },
    ) {
        item { EmptyState(stringResource(R.string.home_empty)) }
    }
}
