package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.between
import app.brokoli5191.selkie.ui.theme.nextColors
import app.brokoli5191.selkie.ui.theme.off

/** What a tap on a row does. */
internal sealed interface RowTap {
    val isChosen: Boolean
        get() = false

    /** Opens something or does something. */
    class Open(val onClick: () -> Unit) : RowTap

    /** Chooses the row instead of another one. */
    class Choose(override val isChosen: Boolean, val onClick: () -> Unit) : RowTap

    /** Chooses the row or leaves it out, whatever the others are. */
    class Check(override val isChosen: Boolean, val onChange: (Boolean) -> Unit) : RowTap
}

/**
 * What all rows are made of. Material puts something before and after the text and takes the taps.
 *
 * It does not get to know the colors. It would let each of them fade on its own, and wherever the
 * whole theme fades into another one, the rows would come in late. It does not get to know either
 * how much text there is. It would make a row higher at once for each line of it.
 *
 * @param tap null for something to read
 * @param staysPlain whether something else in the row shows that it is chosen
 * @param above a few small letters above the [title]
 * @param text what else there is to say below the [title], if there is something right now
 * @param longClickLabel what a screen reader says about [onLongClick]
 */
@Composable
internal fun RowPlace.BasicRow(
    modifier: Modifier = Modifier,
    tap: RowTap? = null,
    enabled: Boolean = true,
    staysPlain: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    above: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    padding: PaddingValues = RowPadding,
    interactions: MutableInteractionSource = remember { MutableInteractionSource() },
    title: @Composable () -> Unit,
) {
    val isChosen = tap?.isChosen == true && !staysPlain
    val colors = colorsOfRow(enabled, isChosen)
    val isPressed = tap != null && interactions.collectIsPressedAsState().value
    val shape =
        animatedShape(
            if (isPressed) shapes.pressed else if (isChosen) shapes.chosen else shapes.resting,
        )
    val place =
        (if (tap == null) modifier else modifier.springy(interactions)).background(
            colors.container,
            shape,
        )
    val materialShapes = if (staysPlain) shapes.plain else shapes.changing
    val onLeading = leading?.colored(colors.icon)
    val onTrailing = trailing?.colored(colors.icon)
    // Whatever stands beside it, the text of a row has the same space above and below it.
    val rest =
        if (tap == null) 0.dp else RowPadding.calculateTopPadding() - padding.calculateTopPadding()
    val middle: @Composable () -> Unit = {
        Column(Modifier.padding(vertical = rest)) {
            if (above != null) Words(colors.quiet, MaterialTheme.typography.labelSmall, above)
            Words(colors.title, MaterialTheme.typography.bodyLarge, title)
            Unfolding(text) { Words(colors.quiet, MaterialTheme.typography.bodyMedium, it) }
        }
    }
    when (tap) {
        null ->
            SegmentedListItem(
                shapes = materialShapes,
                modifier = place,
                enabled = enabled,
                leadingContent = onLeading,
                trailingContent = onTrailing,
                verticalAlignment = Alignment.CenterVertically,
                colors = onlyLight(),
                contentPadding = padding,
                content = middle,
            )

        is RowTap.Open ->
            SegmentedListItem(
                onClick = tap.onClick,
                shapes = materialShapes,
                modifier = place,
                enabled = enabled,
                leadingContent = onLeading,
                trailingContent = onTrailing,
                verticalAlignment = Alignment.CenterVertically,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
                colors = onlyLight(),
                contentPadding = padding,
                interactionSource = interactions,
                content = middle,
            )

        is RowTap.Choose ->
            SegmentedListItem(
                selected = tap.isChosen,
                onClick = tap.onClick,
                shapes = materialShapes,
                modifier = place,
                enabled = enabled,
                leadingContent = onLeading,
                trailingContent = onTrailing,
                verticalAlignment = Alignment.CenterVertically,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
                colors = onlyLight(),
                contentPadding = padding,
                interactionSource = interactions,
                content = middle,
            )

        is RowTap.Check ->
            SegmentedListItem(
                checked = tap.isChosen,
                onCheckedChange = tap.onChange,
                shapes = materialShapes,
                modifier = place,
                enabled = enabled,
                leadingContent = onLeading,
                trailingContent = onTrailing,
                verticalAlignment = Alignment.CenterVertically,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
                colors = onlyLight(),
                contentPadding = padding,
                interactionSource = interactions,
                content = middle,
            )
    }
}

@Composable
private fun Words(color: Color, style: TextStyle, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor provides color,
        LocalTextStyle provides LocalTextStyle.current.merge(style),
        content = content,
    )
}

private fun (@Composable () -> Unit).colored(color: Color): @Composable () -> Unit = {
    CompositionLocalProvider(LocalContentColor provides color, content = this)
}

/** @param quiet for everything that is only an addition to the [title] */
private class RowColors(
    val container: Color,
    val title: Color,
    val quiet: Color,
    val icon: Color,
)

/** How they are in this moment, also on the way from one state to another. */
@Composable
private fun RowPlace.colorsOfRow(enabled: Boolean, isChosen: Boolean): RowColors {
    val scheme = MaterialTheme.colorScheme
    val enabledShare by shareOf(enabled)
    val chosenShare by shareOf(isChosen)
    fun mix(disabled: Color, normal: Color, chosen: Color) =
        between(disabled, between(normal, chosen, chosenShare), enabledShare)
    return RowColors(
        container = mix(color, color, scheme.secondaryContainer),
        title = mix(scheme.off, scheme.onSurface, scheme.onSecondaryContainer),
        quiet = mix(scheme.off, scheme.onSurfaceVariant, scheme.onSecondaryContainer),
        icon =
            mix(
                scheme.onSurface.copy(alpha = 0.38f),
                scheme.onSurfaceVariant,
                scheme.onSecondaryContainer,
            ),
    )
}

@Composable
private fun shareOf(isOn: Boolean): State<Float> =
    // Not the scheme of the theme, which lets things change at once while the colors do.
    animateFloatAsState(if (isOn) 1f else 0f, LocalMotion.current.scheme.defaultEffectsSpec())

/** Material draws nothing but the light below a finger. */
@Composable
private fun onlyLight(): ListItemColors {
    val none = Color.Transparent
    return ListItemDefaults.segmentedColors(
        containerColor = none,
        contentColor = nextColors.onSurface,
        leadingContentColor = none,
        trailingContentColor = none,
        overlineContentColor = none,
        supportingContentColor = none,
        disabledContainerColor = none,
        selectedContainerColor = none,
        selectedContentColor = nextColors.onSecondaryContainer,
    )
}

internal val RowPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
