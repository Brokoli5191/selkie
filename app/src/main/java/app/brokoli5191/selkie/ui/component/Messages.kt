package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.hasLargeText

/**
 * What Selkie says for a moment at the lower edge. It is as wide as the cards and as round as what
 * lies in them.
 *
 * Material's own version has a shadow, which nothing else in the app has, and large text touches
 * its upper edge.
 */
@Composable
internal fun Messages(state: SnackbarHostState) {
    SnackbarHost(state) { message ->
        Surface(
            modifier =
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
            shape = SelkieShapes.Message,
            color = SnackbarDefaults.color,
            contentColor = SnackbarDefaults.contentColor,
        ) {
            if (message.visuals.actionLabel != null && hasLargeText) {
                Column(horizontalAlignment = Alignment.End) {
                    Words(message, Modifier.fillMaxWidth().padding(top = 14.dp))
                    Action(message)
                }
            } else {
                Row(
                    Modifier.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Words(message, Modifier.weight(1f).padding(vertical = 14.dp))
                    Action(message)
                }
            }
        }
    }
}

@Composable
private fun Words(message: SnackbarData, modifier: Modifier) =
    DividingText(
        text = message.visuals.message,
        modifier = modifier.padding(horizontal = 16.dp),
        style = MaterialTheme.typography.bodyMedium,
    )

@Composable
private fun Action(message: SnackbarData) {
    val label = message.visuals.actionLabel ?: return
    TextButton(
        onClick = message::performAction,
        modifier = Modifier.padding(end = 8.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor),
    ) {
        Text(label)
    }
}
