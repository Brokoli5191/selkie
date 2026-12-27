@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.brokoli5191.selkie.ui.component.experimental

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion

/**
 * For a wait of a few seconds that nobody can measure. This is the only file that uses the loading
 * indicator of Material Design.
 */
@Composable
fun Loading(modifier: Modifier = Modifier) {
    if (LocalMotion.current == Motion.Full) {
        LoadingIndicator(modifier)
    } else {
        // It would jump from one shape to the next, so it stays with its first one.
        LoadingIndicator(
            progress = { 0f },
            modifier =
                modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
        )
    }
}
