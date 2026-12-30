package app.brokoli5191.selkie.ui.sheet

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.links.forDisplay
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.RowPlace

/**
 * A link that can be taken out of the list.
 *
 * @param note what there is to know about it, for example that it was downloaded before
 */
@Composable
internal fun RowPlace.LinkRow(
    link: String,
    onClick: () -> Unit,
    note: String? = null,
    onRemove: () -> Unit,
) {
    ActionRow(
        title = link.forDisplay,
        onClick = onClick,
        text = note,
        trailing = {
            IconAction(R.drawable.ic_close, stringResource(R.string.remove_link), onRemove)
        },
    )
}
