package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.RowGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.fadingColor
import app.brokoli5191.selkie.ui.theme.inset

/**
 * A few buttons that belong together, of which one is always chosen. They stand side by side, or on
 * top of each other if that leaves too little space for the words.
 *
 * @param areIconsAbove whether the icons stand above the words. Beside them they need more space.
 * @param isInCard if they fill a card, with [CardGap][app.brokoli5191.selkie.ui.theme.CardGap]
 *   around them
 */
@Composable
fun <T> ConnectedChoice(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    icon: ((T) -> Int)? = null,
    areIconsAbove: Boolean = false,
    isInCard: Boolean = false,
    enabled: (T) -> Boolean = { true },
) {
    val labels = options.map { label(it) }
    val shapes = if (isInCard) SelkieShapes.ChoiceInCard else SelkieShapes.Choice
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        val needed = widestLabel(labels) + SidePadding * 2
        val isStacked = (needed + RowGap) * options.size - RowGap > maxWidth
        // The words are more important than the icons.
        val hasIcons =
            isStacked ||
                areIconsAbove ||
                (needed + IconSpace + RowGap) * options.size - RowGap <= maxWidth
        val option: @Composable (Int, Modifier) -> Unit = { index, optionModifier ->
            val value = options[index]
            Option(
                text = labels[index],
                icon = icon?.takeIf { hasIcons }?.invoke(value),
                isIconAbove = areIconsAbove && !isStacked,
                isSelected = value == selected,
                isEnabled = enabled(value),
                onSelect = { onSelect(value) },
                shapes =
                    if (isStacked) shapes.stacked(index, options.size)
                    else shapes.sideBySide(index, options.size),
                modifier = optionModifier,
            )
        }
        if (isStacked) {
            Column(verticalArrangement = Arrangement.spacedBy(RowGap)) {
                options.indices.forEach { option(it, Modifier.fillMaxWidth()) }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(RowGap)) {
                options.indices.forEach { option(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Option(
    text: String,
    @DrawableRes icon: Int?,
    isIconAbove: Boolean,
    isSelected: Boolean,
    isEnabled: Boolean,
    onSelect: () -> Unit,
    shapes: ToggleButtonShapes,
    modifier: Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    // Material changes them at once, while the corners are still on their way.
    val container = fadingColor(isSelected, on = colors.secondary, off = colors.inset)
    val content = fadingColor(isSelected, on = colors.onSecondary, off = colors.onSurface)
    val interactions = remember { MutableInteractionSource() }
    ToggleButton(
        checked = isSelected,
        onCheckedChange = {
            if (!isSelected) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onSelect()
            }
        },
        modifier =
            modifier.springy(interactions).heightIn(min = 48.dp).semantics {
                role = Role.RadioButton
            },
        enabled = isEnabled,
        icon =
            icon
                ?.takeUnless { isIconAbove }
                ?.let {
                    { LivelyIcon(it, interactions, Modifier.size(20.dp)) }
                },
        shapes = shapes,
        colors =
            ToggleButtonDefaults.colors(
                containerColor = container,
                contentColor = content,
                checkedContainerColor = container,
                checkedContentColor = content,
            ),
        contentPadding =
            PaddingValues(horizontal = SidePadding, vertical = if (isIconAbove) 12.dp else 8.dp),
        interactionSource = interactions,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null && isIconAbove) {
                LivelyIcon(icon, interactions, Modifier.padding(bottom = 6.dp))
            }
            Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun widestLabel(labels: List<String>) =
    with(LocalDensity.current) {
        val measurer = rememberTextMeasurer(labels.size)
        val style = MaterialTheme.typography.labelLarge
        labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp()
    }

private val SidePadding = 12.dp
private val IconSpace = 28.dp
