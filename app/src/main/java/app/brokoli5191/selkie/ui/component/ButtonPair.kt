package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.RowGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.fadingColor

/**
 * One of the two buttons in a [ButtonPair].
 *
 * @param isDestructive whether something is lost by it for good. Then it is red
 */
class PairedAction(
    val text: String,
    @DrawableRes val icon: Int? = null,
    val isEnabled: Boolean = true,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Two ways to go on, side by side at the lower end of a card or a screen and as wide as that. The
 * one that most people want is the second one and gets more space. A finger on one of them makes it
 * wider, and the other one gives way.
 *
 * If there is too little space for the words, the icon goes first. If that is not enough, the
 * buttons lie on top of each other, with the more important one above.
 *
 * @param isMain whether the page is there for this. Then the second one has the strongest color
 * @param isInCard whether they fill a card, with [CardGap][app.brokoli5191.selkie.ui.theme.CardGap]
 *   around them
 * @param quietColor the color of the first one, which has to stand out from what it lies on
 */
@Composable
fun ButtonPair(
    quiet: PairedAction,
    strong: PairedAction,
    modifier: Modifier = Modifier,
    isMain: Boolean = false,
    isInCard: Boolean = true,
    quietColor: Color = MaterialTheme.colorScheme.card,
) {
    val style = MaterialTheme.typography.titleMedium
    val colors = MaterialTheme.colorScheme
    val quietColors = buttonColors(quietColor, colors.onSurface)
    val isRed = strong.isDestructive
    val color = if (isMain) colors.primary else colors.secondary
    val onColor = if (isMain) colors.onPrimary else colors.onSecondary
    val strongColors =
        buttonColors(
            container = fadingColor(isRed, on = colors.error, off = color),
            content = fadingColor(isRed, on = colors.onError, off = onColor),
        )
    val shapes = if (isInCard) SelkieShapes.PairInCard else SelkieShapes.Pair
    val height = if (isInCard) PairHeight else MainHeight
    val haptics = LocalHapticFeedback.current
    val onStrong = {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        strong.onClick()
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val quietNeeds = lineWidth(quiet.text, style) + SidePadding * 2
        val strongNeeds = lineWidth(strong.text, style) + SidePadding * 2
        val space = maxWidth - RowGap
        val isStacked = quietNeeds + strongNeeds > space
        val iconFits = strongNeeds + IconSpace <= if (isStacked) maxWidth else space - quietNeeds
        val iconNeeds = if (iconFits && strong.icon != null) IconSpace else 0.dp
        if (isStacked) {
            Column(verticalArrangement = Arrangement.spacedBy(RowGap)) {
                PairButton(
                    action = strong,
                    onClick = onStrong,
                    colors = strongColors,
                    shapes = shapes.top,
                    modifier = Modifier.fillMaxWidth(),
                    height = height,
                    hasIcon = iconFits,
                )
                PairButton(
                    action = quiet,
                    onClick = quiet.onClick,
                    colors = quietColors,
                    shapes = shapes.bottom,
                    modifier = Modifier.fillMaxWidth(),
                    height = height,
                )
            }
        } else {
            val strongWidth = strongNeeds + iconNeeds
            val quietWidth = maxOf(quietNeeds, minOf(space * SmallestPart, space - strongWidth))
            Pair(
                quietShare = quietWidth / space,
                quietGives = quietWidth - quietNeeds + Spare,
                strongGives = space - quietWidth - strongWidth + Spare,
            ) { isQuiet, buttonModifier, interactions ->
                PairButton(
                    action = if (isQuiet) quiet else strong,
                    onClick = if (isQuiet) quiet.onClick else onStrong,
                    colors = if (isQuiet) quietColors else strongColors,
                    shapes = if (isQuiet) shapes.start else shapes.end,
                    modifier = buttonModifier,
                    height = height,
                    hasIcon = iconFits,
                    interactions = interactions,
                )
            }
        }
    }
}

/** One way to go on, as wide as the card that it lies in. */
@Composable
internal fun LoneButton(action: PairedAction, color: Color, modifier: Modifier = Modifier) {
    PairButton(
        action = action,
        onClick = action.onClick,
        colors = buttonColors(color, MaterialTheme.colorScheme.onSurface),
        shapes = SelkieShapes.ButtonInCard,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun buttonColors(container: Color, content: Color) =
    ButtonDefaults.buttonColors(containerColor = container, contentColor = content)

/**
 * @param quietShare how much of the width is for the first button, from 0 to 1
 * @param quietGives by how much the first button can shrink while its word stays in one line
 * @param strongGives the same for the second one
 */
@Composable
private fun Pair(
    quietShare: Float,
    quietGives: Dp,
    strongGives: Dp,
    button: @Composable (isQuiet: Boolean, Modifier, MutableInteractionSource) -> Unit,
) {
    val quietInteractions = remember { MutableInteractionSource() }
    val strongInteractions = remember { MutableInteractionSource() }
    // Without springs, the button would jump below the finger.
    val canGrow = LocalMotion.current == Motion.Full
    fun ButtonGroupScope.width(
        share: Float,
        gives: Dp,
        interactions: MutableInteractionSource,
    ): Modifier {
        val modifier = Modifier.weight(share)
        return if (canGrow) modifier.animateWidth(interactions, gives) else modifier
    }
    // Both always fit, so there is nothing to show instead of them.
    ButtonGroup(
        overflowIndicator = {},
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RowGap),
    ) {
        customItem(
            buttonGroupContent = {
                button(true, width(quietShare, quietGives, quietInteractions), quietInteractions)
            },
            menuContent = {},
        )
        customItem(
            buttonGroupContent = {
                button(
                    false,
                    width(1 - quietShare, strongGives, strongInteractions),
                    strongInteractions,
                )
            },
            menuContent = {},
        )
    }
}

@Composable
private fun PairButton(
    action: PairedAction,
    onClick: () -> Unit,
    colors: ButtonColors,
    shapes: ButtonShapes,
    modifier: Modifier,
    height: Dp = PairHeight,
    hasIcon: Boolean = true,
    interactions: MutableInteractionSource? = null,
) {
    val ownInteractions = interactions ?: remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier.heightIn(min = height),
        enabled = action.isEnabled,
        colors = colors,
        contentPadding = PaddingValues(horizontal = LeastPadding, vertical = 10.dp),
        interactionSource = ownInteractions,
    ) {
        if (hasIcon && action.icon != null) {
            LivelyIcon(action.icon, ownInteractions, Modifier.size(IconSize))
            Spacer(Modifier.width(IconSpace - IconSize))
        }
        DividingText(
            text = action.text,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** How much space [text] takes in one line. */
@Composable
internal fun lineWidth(text: String, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val width = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
    return with(LocalDensity.current) { width.toDp() }
}

private val PairHeight = 56.dp
private val SidePadding = 16.dp

/** What stays of [SidePadding] while the other button is wider. */
private val LeastPadding = 8.dp
private val Spare = (SidePadding - LeastPadding) * 2
private val IconSize = 24.dp
private val IconSpace = 32.dp

/** How much of the width the first button gets at least, also if its word is short. */
private const val SmallestPart = 0.34f
