package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import app.brokoli5191.selkie.ui.icon.LivelyIcon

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
    val interactions = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier.springy(interactions).heightIn(min = ButtonHeight),
        enabled = enabled,
        contentPadding = Space,
        interactionSource = interactions,
    ) {
        Label(text, icon, interactions)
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
    val interactions = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier.springy(interactions).heightIn(min = ButtonHeight),
        enabled = enabled,
        colors =
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        contentPadding = Space,
        interactionSource = interactions,
    ) {
        Label(text, icon, interactions)
    }
}

/** Only words, for something that few people need. */
@Composable
fun PlainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight),
) {
    TextButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        contentPadding = contentPadding,
    ) {
        DividingText(text)
    }
}

/** Stands below a text like another line of it, although a button has some space around it. */
@Composable
fun InlineButton(
    text: String,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    // With less above and below, two lines would come closer to the text than one does.
    val space = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    PlainButton(text, onClick, Modifier.reachesOut(sides = 16.dp, ends = 8.dp), color, space)
}

/** Lets the empty space around something lie outside of its place. */
private fun Modifier.reachesOut(sides: Dp, ends: Dp): Modifier = layout { content, constraints ->
    val x = sides.roundToPx()
    val y = ends.roundToPx()
    val placeable = content.measure(constraints.offset(horizontal = 2 * x, vertical = 2 * y))
    layout(placeable.width - 2 * x, placeable.height - 2 * y) { placeable.placeRelative(-x, -y) }
}

@Composable
private fun Label(text: String, @DrawableRes icon: Int?, interactions: InteractionSource) {
    if (icon != null) {
        LivelyIcon(icon, interactions, Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
    }
    DividingText(
        text = text,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleSmall,
    )
}

private val ButtonHeight = 56.dp
private val Space = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
