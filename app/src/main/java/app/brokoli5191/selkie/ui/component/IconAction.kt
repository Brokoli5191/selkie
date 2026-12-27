package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import app.brokoli5191.selkie.ui.component.experimental.WithTooltip

/** A button that is only an icon. Its [label] is read aloud and shows up after a long press. */
@Composable
fun IconAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    WithTooltip(label, modifier) {
        IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), enabled = enabled) {
            Icon(painterResource(icon), contentDescription = label)
        }
    }
}
