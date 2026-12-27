package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Stands where a list will be, and says in one sentence how something gets there.
 *
 * @param text can only be null if there is a [title]
 */
@Composable
fun EmptyState(text: String?, modifier: Modifier = Modifier, title: String? = null) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = if (isLow) 16.dp else 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Emblem(Modifier.size(if (isLow) 88.dp else 136.dp))
        if (title != null) {
            Text(
                text = title,
                modifier = Modifier.padding(top = 24.dp),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
        }
        if (text != null) {
            Text(
                text = text,
                modifier =
                    Modifier.widthIn(max = 360.dp)
                        .padding(top = if (title == null) 24.dp else 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}
