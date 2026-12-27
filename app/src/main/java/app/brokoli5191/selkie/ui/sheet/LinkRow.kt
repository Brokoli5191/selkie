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
 * @param isSaved whether there is a file from it already
 */
@Composable
internal fun RowPlace.LinkRow(
    link: String,
    onClick: () -> Unit,
    isSaved: Boolean = false,
    onRemove: () -> Unit,
) {
    ActionRow(
        title = link.forDisplay,
        onClick = onClick,
        text = if (isSaved) stringResource(R.string.already_saved) else null,
        trailing = {
            IconAction(R.drawable.ic_close, stringResource(R.string.remove_link), onRemove)
        },
    )
}
