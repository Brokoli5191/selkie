package app.brokoli5191.selkie.ui.crash

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.TextRow
import app.brokoli5191.selkie.ui.component.group

@Composable
fun CrashReportScreen(report: String, onRestart: () -> Unit, onClose: () -> Unit) {
    Screen(
        title = stringResource(R.string.unknown_error_title),
        onBack = onClose,
        mainAction = { MainButton(stringResource(R.string.start), onRestart) },
    ) {
        group { row { TextRow(stringResource(R.string.details), report) } }
    }
}
