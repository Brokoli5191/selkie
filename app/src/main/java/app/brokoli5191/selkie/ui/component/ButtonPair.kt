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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card

/** One of the two buttons in a [ButtonPair]. */
class PairedAction(
    val text: String,
    @DrawableRes val icon: Int? = null,
    val onClick: () -> Unit,
)

/**
 * Two ways to go on, side by side at the lower end of a card and as wide as the card. The one that
 * most people want is the second one and gets more space. A finger on one of them makes it wider,
 * and the other one gives way.
 *
 * If there is too little space for the words, the icon goes first. If that is not enough, the
 * buttons lie on top of each other, with the more important one above.
 *
 * It needs [CardGap][app.brokoli5191.selkie.ui.theme.CardGap] around it.
 *
 * @param isMain whether the page is there for this. Then the second one has the dog-ear and the
 *   strongest color
 */
@Composable
fun ButtonPair(
    quiet: PairedAction,
    strong: PairedAction,
    modifier: Modifier = Modifier,
    isMain: Boolean = false,
) {
    val style = MaterialTheme.typography.titleMedium
    val colors = MaterialTheme.colorScheme
    val quietColors =
        ButtonDefaults.buttonColors(
            containerColor = colors.card,
            contentColor = colors.onSurface,
        )
    val strongColors =
        ButtonDefaults.buttonColors(
            containerColor = if (isMain) colors.primary else colors.secondary,
            contentColor = if (isMain) colors.onPrimary else colors.onSecondary,
        )
    val haptics = LocalHapticFeedback.current
    val onStrong = {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        strong.onClick()
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val quietNeeds = lineWidth(quiet.text, style) + SidePadding * 2
        val strongNeeds = lineWidth(strong.text, style) + SidePadding * 2
        val space = maxWidth - PairGap
        val isStacked = quietNeeds + strongNeeds > space
        val iconFits = strongNeeds + IconSpace <= if (isStacked) maxWidth else space - quietNeeds
        val iconNeeds = if (iconFits && strong.icon != null) IconSpace else 0.dp
        if (isStacked) {
            Column(verticalArrangement = Arrangement.spacedBy(PairGap)) {
                PairButton(
                    action = strong,
                    onClick = onStrong,
                    colors = strongColors,
                    shapes = if (isMain) SelkieShapes.PairTopMain else SelkieShapes.PairTop,
                    modifier = Modifier.fillMaxWidth(),
                    hasIcon = iconFits,
                )
                PairButton(
                    action = quiet,
                    onClick = quiet.onClick,
                    colors = quietColors,
                    shapes = SelkieShapes.PairBottom,
                    modifier = Modifier.fillMaxWidth(),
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
                    shapes =
                        when {
                            isQuiet -> SelkieShapes.PairStart
                            isMain -> SelkieShapes.PairEndMain
                            else -> SelkieShapes.PairEnd
                        },
                    modifier = buttonModifier,
                    hasIcon = iconFits,
                    interactions = interactions,
                )
            }
        }
    }
}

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
        horizontalArrangement = Arrangement.spacedBy(PairGap),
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
    hasIcon: Boolean = true,
    interactions: MutableInteractionSource? = null,
) {
    Button(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier.heightIn(min = PairHeight),
        colors = colors,
        contentPadding = PaddingValues(horizontal = LeastPadding, vertical = 10.dp),
        interactionSource = interactions,
    ) {
        if (hasIcon && action.icon != null) {
            Icon(painterResource(action.icon), contentDescription = null, Modifier.size(IconSize))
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
private val PairGap = 4.dp
private val SidePadding = 16.dp

/** What stays of [SidePadding] while the other button is wider. */
private val LeastPadding = 8.dp
private val Spare = (SidePadding - LeastPadding) * 2
private val IconSize = 24.dp
private val IconSpace = 32.dp

/** How much of the width the first button gets at least, also if its word is short. */
private const val SmallestPart = 0.34f
