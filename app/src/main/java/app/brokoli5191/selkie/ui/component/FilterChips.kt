package app.brokoli5191.selkie.ui.component

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.inset

/**
 * One line of filters. If they do not fit, they scroll sideways up to the edges of the screen.
 *
 * @param margin free space beside the list that the filters are in
 */
@Composable
fun FilterChips(
    modifier: Modifier = Modifier,
    margin: Dp = contentMargin(),
    chips: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .reachInto(margin)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = margin),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = chips,
    )
}

/** One of many short things to choose from, all of them in view. They wrap into several lines. */
@Composable
fun <T> OptionChips(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterToggle(
                text = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.semantics { role = Role.RadioButton },
                container = MaterialTheme.colorScheme.inset,
            )
        }
    }
}

/** Uses the free space on both sides as well. */
private fun Modifier.reachInto(margin: Dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val row = measurable.measure(constraints.offset(horizontal = 2 * extra))
    layout(row.width - 2 * extra, row.height) { row.place(-extra, 0) }
}

/** Narrows a list down while it is selected. */
@Composable
fun FilterToggle(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.card,
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    // What was selected before the page came up stays as it is.
    var isNew by remember { mutableStateOf(!selected) }
    LaunchedEffect(selected) { if (!selected) isNew = true }
    FilterChip(
        selected = selected,
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        label = { Text(text) },
        shapes = SelkieShapes.Filter,
        modifier = modifier.springy(interactions),
        leadingIcon =
            if (selected) {
                {
                    LivelyIcon(
                        icon = R.drawable.ic_check,
                        interactions = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                        isNew = isNew,
                    )
                }
            } else {
                null
            },
        colors =
            FilterChipDefaults.filterChipColors(
                containerColor = container,
                labelColor = colors.onSurface,
                // The same as in a ConnectedChoice, which can stand right next to it.
                selectedContainerColor = colors.secondary,
                selectedLabelColor = colors.onSecondary,
                selectedLeadingIconColor = colors.onSecondary,
            ),
        border = null,
        interactionSource = interactions,
    )
}
