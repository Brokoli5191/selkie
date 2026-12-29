package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.CardGap
import app.brokoli5191.selkie.ui.theme.hasLargeText
import app.brokoli5191.selkie.ui.theme.off
import kotlin.math.roundToInt

/**
 * Opens something or does something.
 *
 * @param text what is set now, or what will happen
 * @param tint lets the [icon] lie on a coin of this color
 * @param isCounting whether there is a number in [text] that changes while somebody looks at it
 */
@Composable
fun RowPlace.ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    tint: Tint? = null,
    enabled: Boolean = true,
    isCounting: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactions = remember { MutableInteractionSource() }
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier.springy(interactions),
        enabled = enabled,
        leadingContent =
            icon?.let {
                {
                    if (tint == null) LivelyIcon(it, interactions)
                    else RoundIcon(it, tint, interactions = interactions)
                }
            },
        trailingContent = trailing,
        supportingContent =
            text?.let { { if (isCounting) CountingText(it) else DividingText(it) } },
        verticalAlignment = Alignment.CenterVertically,
        colors = rowColors(color),
        contentPadding = if (tint == null) RowPadding else CoinRowPadding,
        interactionSource = interactions,
    ) {
        DividingText(title)
    }
}

/** Its digits move on like those of a meter. Large letters may need syllables, a meter has none. */
@Composable
private fun CountingText(text: String) {
    if (hasLargeText) DividingText(text)
    else RollingNumber(text, style = LocalTextStyle.current, wraps = true)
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
            thumbContent = { SwitchMark(checked) },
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
    val interactions = remember { MutableInteractionSource() }
    SegmentedListItem(
        selected = selected,
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        shapes = shapes,
        modifier = modifier.springy(interactions),
        enabled = enabled,
        leadingContent = { RadioButton(selected, onClick = null, enabled = enabled) },
        supportingContent = text?.let { { DividingText(it) } },
        verticalAlignment = Alignment.CenterVertically,
        onLongClick = onLongClick,
        onLongClickLabel = longClickLabel,
        colors = rowColors(color),
        contentPadding = RowPadding,
        interactionSource = interactions,
    ) {
        DividingText(title)
    }
}

/**
 * One of several things of which any number can be chosen.
 *
 * @param icon lies on a coin that has its color, [tint], only while the row is chosen. The color of
 *   the row stays as it is then.
 * @param longClickLabel what a screen reader says about [onLongClick]
 */
@Composable
fun RowPlace.CheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    tint: Tint = Tint.First,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }
    SegmentedListItem(
        checked = checked,
        onCheckedChange = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onCheckedChange(it)
        },
        shapes =
            if (icon == null) shapes
            else remember(shapes) { shapes.copy(selectedShape = shapes.shape) },
        modifier = modifier.springy(interactions),
        enabled = enabled,
        leadingContent = {
            if (icon == null) CheckCircle(checked, enabled = enabled)
            else RoundIcon(icon, tint, isOn = checked)
        },
        trailingContent = if (icon == null) null else ({ CheckCircle(checked, enabled = enabled) }),
        supportingContent = text?.let { { DividingText(it) } },
        verticalAlignment = Alignment.CenterVertically,
        onLongClick = onLongClick,
        onLongClickLabel = longClickLabel,
        colors = if (icon == null) rowColors(color) else rowColors(color, chosen = color),
        contentPadding = if (icon == null) RowPadding else CoinRowPadding,
        interactionSource = interactions,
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
    @DrawableRes icon: Int? = null,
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
        icon = icon,
        enabled = count > 0,
        isCounting = true,
    ) {
        CheckCircle(state, enabled = count > 0)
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

/**
 * A few things to choose from, all of them in view.
 *
 * @param icon beside the title
 * @param optionIcon above the words of each option
 */
@Composable
fun <T> RowPlace.ConnectedChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    optionIcon: ((T) -> Int)? = null,
    enabled: Boolean = true,
) {
    PlainRow(modifier, enabled, PaddingValues(CardGap)) {
        Column {
            RowTitle(
                title = title,
                text = text,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp, end = 12.dp, bottom = 12.dp),
                enabled = enabled,
                icon = icon,
                iconFollows = selected,
            )
            ConnectedChoice(
                options = options,
                selected = selected,
                onSelect = onSelect,
                label = label,
                icon = optionIcon,
                areIconsAbove = true,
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
    @DrawableRes icon: Int? = null,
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
                RowTitle(title, text, Modifier.weight(1f), enabled, icon, iconFollows = value)
                RollingNumber(
                    text = shown,
                    modifier = Modifier.padding(start = 16.dp).clearAndSetSemantics {},
                    style = MaterialTheme.typography.titleMedium,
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

/**
 * Something to read.
 *
 * @param tint lets the [icon] lie on a coin, which has this color unless the row is not [enabled]
 */
@Composable
fun RowPlace.TextRow(
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    tint: Tint? = null,
    enabled: Boolean = true,
) {
    if (icon == null || tint == null) {
        PlainRow(modifier, enabled) { RowTitle(title, text, enabled = enabled, icon = icon) }
    } else {
        PlainRow(modifier, enabled, CoinRowPadding) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(icon, tint, Modifier.padding(end = 12.dp), isOn = enabled)
                RowTitle(title, text, enabled = enabled)
            }
        }
    }
}

/**
 * What a row is about, if there is more in it than that.
 *
 * @param iconFollows the icon moves when this changes, because nobody taps the row itself
 */
@Composable
private fun RowTitle(
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    iconFollows: Any? = null,
) {
    val quiet =
        if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            LivelyIcon(
                icon = icon,
                interactions = null,
                // The same space as between the two in all other rows.
                modifier = Modifier.padding(end = 12.dp),
                tint = quiet,
                about = iconFollows,
            )
        }
        Column {
            DividingText(title)
            if (text != null) {
                DividingText(
                    text = text,
                    modifier = Modifier.padding(top = 2.dp),
                    color = quiet,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
internal fun rowColors(container: Color): ListItemColors =
    ListItemDefaults.segmentedColors(
        containerColor = container,
        disabledContainerColor = container,
        disabledContentColor = MaterialTheme.colorScheme.off,
        disabledSupportingContentColor = MaterialTheme.colorScheme.off,
    )

/** The same for a row in which something else shows that it is [chosen]. */
@Composable
internal fun rowColors(container: Color, chosen: Color): ListItemColors {
    val colors = rowColors(container)
    return colors.copy(
        selectedContainerColor = chosen,
        selectedContentColor = colors.contentColor,
        selectedLeadingContentColor = colors.leadingContentColor,
        selectedTrailingContentColor = colors.trailingContentColor,
        selectedOverlineContentColor = colors.overlineContentColor,
        selectedSupportingContentColor = colors.supportingContentColor,
    )
}

internal val RowPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)

/** A coin is wider than an icon, and it follows the round end of the row. */
private val CoinRowPadding = PaddingValues(start = 14.dp, top = 12.dp, end = 20.dp, bottom = 12.dp)
