package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.brokoli5191.selkie.ui.component.experimental.WithTooltip
import app.brokoli5191.selkie.ui.icon.LivelyIcon

/** A button that is only an icon. Its [label] is read aloud and shows up after a long press. */
@Composable
fun IconAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactions = remember { MutableInteractionSource() }
    WithTooltip(label, modifier) {
        IconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.springy(interactions),
            enabled = enabled,
            interactionSource = interactions,
        ) {
            LivelyIcon(icon, interactions, contentDescription = label)
        }
    }
}
