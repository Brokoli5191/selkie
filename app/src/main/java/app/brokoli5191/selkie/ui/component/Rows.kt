package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.counting
import app.brokoli5191.selkie.ui.theme.off
import kotlin.math.roundToInt

/**
 * Opens something or does something.
 *
 * @param text what is set now, or what will happen
 */
@Composable
fun RowPlace.ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier,
        enabled = enabled,
        leadingContent = icon?.let { { RowIcon(it) } },
        trailingContent = trailing,
        supportingContent = text?.let { { Text(it) } },
        verticalAlignment = Alignment.CenterVertically,
        colors = rowColors(color),
        contentPadding = RowPadding,
    ) {
        DividingText(title)
    }
}

/** Turns something on or off. */
@Composable
fun RowPlace.SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    ActionRow(
        title = title,
        onClick = {
            haptics.performHapticFeedback(
                if (checked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
            )
            onCheckedChange(!checked)
        },
        modifier =
            modifier.semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            },
        text = text,
        icon = icon,
        enabled = enabled,
    ) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            // Not everybody can tell the two states apart by their color.
            thumbContent = {
                Icon(
                    painterResource(if (checked) R.drawable.ic_check else R.drawable.ic_close),
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
            enabled = enabled,
            colors = switchColors(color),
        )
    }
}

/**
 * Material mixes the colors of a switch that is off for something as dark as the screen. On a row
 * in the dark theme, nothing would be left of it.
 */
@Composable
private fun switchColors(row: Color): SwitchColors {
    val pale = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f).compositeOver(row)
    return SwitchDefaults.colors(
        disabledCheckedThumbColor = row,
        disabledCheckedTrackColor = pale,
        disabledCheckedIconColor = MaterialTheme.colorScheme.off,
        disabledUncheckedThumbColor = pale,
        disabledUncheckedTrackColor = row,
        disabledUncheckedBorderColor = pale,
        disabledUncheckedIconColor = row,
    )
}

/**
 * One of several things of which only one can be chosen.
 *
 * @param longClickLabel what a screen reader says about [onLongClick]
 */
@Composable
fun RowPlace.ChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    SegmentedListItem(
        selected = selected,
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        shapes = shapes,
        modifier = modifier,
        enabled = enabled,
        leadingContent = { RadioButton(selected, onClick = null, enabled = enabled) },
        supportingContent = text?.let { { Text(it) } },
        verticalAlignment = Alignment.CenterVertically,
        onLongClick = onLongClick,
        onLongClickLabel = longClickLabel,
        colors = rowColors(color),
        contentPadding = RowPadding,
    ) {
        DividingText(title)
    }
}

/**
 * One of several things of which any number can be chosen.
 *
 * @param longClickLabel what a screen reader says about [onLongClick]
 */
@Composable
fun RowPlace.CheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    SegmentedListItem(
        checked = checked,
        onCheckedChange = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onCheckedChange(it)
        },
        shapes = shapes,
        modifier = modifier,
        enabled = enabled,
        leadingContent = { Checkbox(checked, onCheckedChange = null, enabled = enabled) },
        supportingContent = text?.let { { Text(it) } },
        verticalAlignment = Alignment.CenterVertically,
        onLongClick = onLongClick,
        onLongClickLabel = longClickLabel,
        colors = rowColors(color),
        contentPadding = RowPadding,
    ) {
        DividingText(title)
    }
}

/**
 * Chooses everything in a list, or nothing if everything is chosen.
 *
 * @param chosen how many are chosen
 * @param count how many there are
 */
@Composable
fun RowPlace.AllRow(
    title: String,
    chosen: Int,
    count: Int,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val state =
        when (chosen) {
            0 -> ToggleableState.Off
            count -> ToggleableState.On
            else -> ToggleableState.Indeterminate
        }
    ActionRow(
        title = title,
        onClick = {
            haptics.performHapticFeedback(
                if (state == ToggleableState.On) HapticFeedbackType.ToggleOff
                else HapticFeedbackType.ToggleOn,
            )
            onToggle()
        },
        modifier =
            modifier.semantics {
                role = Role.Checkbox
                toggleableState = state
            },
        text = stringResource(R.string.selected_count, chosen, count),
        enabled = count > 0,
    ) {
        TriStateCheckbox(state, onClick = null, enabled = count > 0)
    }
}

/**
 * Shows what is set and opens a dialog with everything that could be.
 *
 * @param text something else to show, for example why nothing can be chosen
 */
@Composable
fun <T> RowPlace.PickerRow(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    explanation: (@Composable (T) -> String?)? = null,
    text: String? = null,
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    ActionRow(
        title = title,
        onClick = { isOpen = true },
        modifier = modifier,
        text = text ?: label(selected),
        icon = icon,
        enabled = enabled,
    )
    if (isOpen) {
        ChoiceDialog(
            title = title,
            options = options,
            selected = selected,
            onSelect = onSelect,
            label = label,
            explanation = explanation,
            onDismiss = { isOpen = false },
        )
    }
}

/** A few things to choose from, all of them in view. */
@Composable
fun <T> RowPlace.ConnectedChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    text: String? = null,
    accent: Boolean = false,
    enabled: Boolean = true,
) {
    PlainRow(modifier, enabled, PaddingValues(CardGap)) {
        Column {
            Column(Modifier.padding(start = 12.dp, top = 6.dp, end = 12.dp, bottom = 12.dp)) {
                RowTitle(title, text, enabled)
            }
            ConnectedChoice(
                options = options,
                selected = selected,
                onSelect = onSelect,
                label = label,
                accent = accent,
                isInCard = true,
                enabled = { enabled },
            )
        }
    }
}

/**
 * A number between two others. It counts once the finger lets go.
 *
 * @param label how the number is written
 */
@Composable
fun RowPlace.SliderRow(
    title: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    label: @Composable (Int) -> String,
    modifier: Modifier = Modifier,
    text: String? = null,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val slider =
        rememberSliderState(
            value = value.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
            trackRange = range.first.toFloat()..range.last.toFloat(),
        )
    LaunchedEffect(value) { slider.value = value.toFloat() }
    val shown = label(slider.value.roundToInt())
    PlainRow(modifier, enabled) {
        Column {
            Row {
                Column(Modifier.weight(1f)) { RowTitle(title, text, enabled) }
                Text(
                    text = shown,
                    modifier = Modifier.padding(start = 16.dp).clearAndSetSemantics {},
                    style = MaterialTheme.typography.titleMedium.counting(),
                )
            }
            Slider(
                state = slider,
                onValueChange = {
                    if (it.roundToInt() != slider.value.roundToInt()) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    }
                    slider.value = it
                },
                modifier =
                    Modifier.padding(top = 8.dp).semantics {
                        contentDescription = title
                        stateDescription = shown
                    },
                enabled = enabled,
                onValueChangeFinished = { onValueChange(slider.value.roundToInt()) },
                track = {
                    // Otherwise there would be a dot for every number.
                    SliderDefaults.Track(
                        sliderState = it,
                        enabled = enabled,
                        drawStopIndicator = null,
                        drawTick = { _, _ -> },
                    )
                },
            )
        }
    }
}

/**
 * Something to read, or anything that has no row of its own.
 *
 * @param padding `CardGap` for something that fills the row
 */
@Composable
fun RowPlace.PlainRow(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    padding: PaddingValues = RowPadding,
    content: @Composable () -> Unit,
) {
    SegmentedListItem(
        shapes = shapes,
        modifier = modifier,
        enabled = enabled,
        verticalAlignment = Alignment.CenterVertically,
        colors = rowColors(color),
        contentPadding = padding,
        content = content,
    )
}

/** At the end of a row that leads to another app. */
@Composable
fun LeavesSelkie() {
    Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null)
}

/** Something to read. */
@Composable
fun RowPlace.TextRow(
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    PlainRow(modifier, enabled) { Column { RowTitle(title, text, enabled) } }
}

@Composable
private fun RowTitle(title: String, text: String?, enabled: Boolean = true) {
    DividingText(title)
    if (text != null) {
        Text(
            text = text,
            modifier = Modifier.padding(top = 2.dp),
            color =
                if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                else LocalContentColor.current,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun RowIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null)
}

@Composable
internal fun rowColors(container: Color): ListItemColors =
    ListItemDefaults.segmentedColors(
        containerColor = container,
        disabledContainerColor = container,
        disabledContentColor = MaterialTheme.colorScheme.off,
        disabledSupportingContentColor = MaterialTheme.colorScheme.off,
    )

internal val RowPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
