package app.brokoli5191.selkie.ui.history

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.ui.component.CheckCircle
import app.brokoli5191.selkie.ui.component.Exchange
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MediaRow
import app.brokoli5191.selkie.ui.component.animatedShape
import app.brokoli5191.selkie.ui.component.latest
import app.brokoli5191.selkie.ui.component.picture
import app.brokoli5191.selkie.ui.component.springy
import app.brokoli5191.selkie.ui.text.summary
import app.brokoli5191.selkie.ui.theme.SelkieShape
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card

/**
 * One download in the history. A tap opens it, or chooses it as soon as another one is chosen.
 *
 * @param isChosen null while nothing is chosen at all
 * @param showsUploader whether to say who made it, because the search looks there as well
 */
@Composable
internal fun HistoryItem(
    entry: HistoryEntry,
    corners: SelkieShape,
    isFileGone: Boolean,
    isChosen: Boolean?,
    showsUploader: Boolean,
    actions: HistoryActions,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val colors = MaterialTheme.colorScheme
    val color by
        animateColorAsState(
            targetValue = if (isChosen == true) colors.secondaryContainer else colors.card,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        )
    Surface(
        modifier = modifier.springy(interactions).fillMaxWidth(),
        shape =
            animatedShape(
                when {
                    isPressed -> SelkieShapes.CardPressed
                    isChosen == true -> SelkieShapes.Card
                    else -> corners
                },
            ),
        color = color,
        contentColor = colors.onSurface,
    ) {
        MediaRow(
            title = entry.title,
            picture = entry.picture,
            type = entry.types.firstOrNull(),
            trailing = {
                val chosen = latest(isChosen)
                Exchange(isChosen == null) { isResting ->
                    if (isResting) {
                        IconAction(
                            icon = R.drawable.ic_more_vert,
                            label = stringResource(R.string.more_about, entry.title),
                            onClick = { actions.showDetails(entry) },
                        )
                    } else {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CheckCircle(chosen == true)
                        }
                    }
                }
            },
            modifier =
                if (isChosen == null) Modifier.opensOrStarts(entry, actions, interactions)
                else Modifier.toggles(entry, isChosen, actions, interactions),
        ) {
            if (showsUploader && entry.uploader.isNotEmpty()) Fact(entry.uploader, maxLines = 2)
            Fact(if (isFileGone) stringResource(R.string.file_deleted) else entry.summary())
        }
    }
}

@Composable
private fun Modifier.opensOrStarts(
    entry: HistoryEntry,
    actions: HistoryActions,
    interactions: MutableInteractionSource,
): Modifier =
    combinedClickable(
        interactionSource = interactions,
        indication = ripple(),
        onLongClickLabel = stringResource(R.string.select),
        onLongClick = { actions.toggle(entry) },
        onClick = { actions.open(entry) },
    )

@Composable
private fun Modifier.toggles(
    entry: HistoryEntry,
    isChosen: Boolean,
    actions: HistoryActions,
    interactions: MutableInteractionSource,
): Modifier {
    val haptics = LocalHapticFeedback.current
    return toggleable(
        value = isChosen,
        interactionSource = interactions,
        indication = ripple(),
        role = Role.Checkbox,
        onValueChange = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            actions.toggle(entry)
        },
    )
}

@Composable
private fun Fact(text: String, maxLines: Int = Int.MAX_VALUE) {
    Text(
        text = text,
        modifier = Modifier.padding(top = 2.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyMedium,
    )
}
