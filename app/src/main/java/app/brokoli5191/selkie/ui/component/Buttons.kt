package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.dividingLongWords

/**
 * What is most likely wanted next, on a page that has no [MainButton].
 *
 * @param shapes something else if the button fills a card
 */
@Composable
fun StrongButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    shapes: ButtonShapes = ButtonDefaults.shapes(),
) {
    Button(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier.heightIn(min = ButtonHeight),
        enabled = enabled,
        contentPadding = Space,
    ) {
        Label(text, icon)
    }
}

/** Something useful that is not as important as the [StrongButton] beside it. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    shapes: ButtonShapes = ButtonDefaults.shapes(),
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier.heightIn(min = ButtonHeight),
        enabled = enabled,
        contentPadding = Space,
    ) {
        Label(text, icon)
    }
}

@Composable
private fun Label(text: String, @DrawableRes icon: Int?) {
    if (icon != null) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
    }
    Text(
        text = text,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleSmall.dividingLongWords(text),
    )
}

private val ButtonHeight = 52.dp
private val Space = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
