package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.scene.Picture
import app.brokoli5191.selkie.ui.scene.Scene
import app.brokoli5191.selkie.ui.theme.balanced

/**
 * Stands where a list will be, and says in one sentence how something gets there.
 *
 * @param icon for what is not there
 * @param text can only be null if there is a [title]
 * @param isDone whether there is nothing more to do because everything has gone well
 */
@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    text: String?,
    modifier: Modifier = Modifier,
    title: String? = null,
    isDone: Boolean = false,
) =
    EmptyState(text, title, modifier.padding(top = if (isLow) 16.dp else 40.dp)) {
        Sign(icon, size = if (isLow) 80.dp else 112.dp, isDone = isDone)
    }

/** The same with a picture, for the pages on which everybody begins. */
@Composable
fun EmptyState(picture: Picture, text: String, modifier: Modifier = Modifier) =
    EmptyState(text, title = null, modifier) {
        val size =
            if (isLow) Modifier.height(140.dp).aspectRatio(16f / 9) else Modifier.fillMaxWidth()
        Scene(picture, size)
    }

@Composable
private fun EmptyState(
    text: String?,
    title: String?,
    modifier: Modifier,
    picture: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(bottom = if (isLow) 16.dp else 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        picture()
        if (title != null) {
            DividingText(
                text = title,
                modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
        }
        if (text != null) {
            DividingText(
                text = text,
                modifier =
                    Modifier.padding(horizontal = 24.dp)
                        .widthIn(max = 360.dp)
                        .padding(top = if (title == null) 24.dp else 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge.balanced(),
                textAlign = TextAlign.Center,
            )
        }
    }
}
