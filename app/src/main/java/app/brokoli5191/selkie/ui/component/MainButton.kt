package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.component.experimental.Loading
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.inset
import kotlin.math.roundToInt

/** Whether a [MainButton] shrinks to its icon, because somebody reads on in the list below it. */
internal val LocalStepsAside = compositionLocalOf { false }

/**
 * What a screen is there for. Only one is in view, either this one or a [MainSplitButton].
 *
 * @param isWide whether it takes all the width that there is
 * @param isBusy whether it does something right now that takes a while. It needs an [icon] then.
 */
@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    isWide: Boolean = false,
    isBusy: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }
    val side = if (icon == null) 28.dp else CoinGap
    Button(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onClick()
        },
        shapes = SelkieShapes.MainAction,
        modifier =
            modifier
                .then(if (isWide) Modifier.fillMaxWidth() else Modifier)
                .springy(interactions)
                .heightIn(min = MainHeight),
        enabled = enabled && !isBusy,
        colors = mainColors(isBusy),
        contentPadding =
            PaddingValues(
                start = side,
                top = CoinGap,
                end = side,
                bottom = CoinGap,
            ),
        interactionSource = interactions,
    ) {
        MainLabel(text, icon, interactions, enabled, isWide, isBusy)
    }
}

/**
 * A [MainButton] with a round button beside it for other ways to do the same.
 *
 * @param isOpen whether the other ways are in view
 * @param moreLabel what a screen reader says about the round button
 * @param enabled whether the main button can be pressed. The other ways are always there.
 */
@Composable
fun MainSplitButton(
    text: String,
    onClick: () -> Unit,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    moreLabel: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainButton(text, onClick, Modifier.weight(1f), icon, enabled, isWide = true)
        MoreButton(isOpen, onOpenChange, moreLabel)
    }
}

@Composable
private fun MoreButton(isOpen: Boolean, onOpenChange: (Boolean) -> Unit, label: String) {
    val interactions = remember { MutableInteractionSource() }
    SplitButtonDefaults.TrailingButton(
        checked = isOpen,
        onCheckedChange = onOpenChange,
        modifier =
            Modifier.springy(interactions).size(MainHeight).semantics {
                contentDescription = label
                role = Role.DropdownList
            },
        shapes = SelkieShapes.MoreActions,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        contentPadding = PaddingValues(0.dp),
        interactionSource = interactions,
    ) {
        val turn by
            animateFloatAsState(
                targetValue = if (isOpen) 180f else 0f,
                animationSpec = curves.fastSpatialSpec(),
            )
        Icon(
            painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = null,
            modifier = Modifier.graphicsLayer { rotationZ = turn },
        )
    }
}

/**
 * The icon lies in the round end of the button like a coin, and the words are in the middle of what
 * is left. In a wide button they are in the middle of all of it, if there is enough space.
 */
@Composable
private fun RowScope.MainLabel(
    text: String,
    @DrawableRes icon: Int?,
    interactions: InteractionSource,
    enabled: Boolean,
    isWide: Boolean,
    isBusy: Boolean,
) {
    val style = MaterialTheme.typography.titleMedium
    val isSmall = LocalStepsAside.current && icon != null && !isWide
    val room by
        animateFloatAsState(
            targetValue = if (isSmall) 0f else 1f,
            animationSpec = LocalMotion.current.rearranging(),
        )
    Layout(
        content = {
            Text(
                text = text,
                modifier = Modifier.graphicsLayer { alpha = room },
                textAlign = TextAlign.Center,
                autoSize = style.wholeWords,
                style = style,
            )
            if (icon != null) Coin(icon, interactions, enabled, isBusy)
        },
        modifier = Modifier.weight(1f, fill = isWide),
    ) { measurables, constraints ->
        val coin = measurables.getOrNull(1)?.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val coinSpace = if (coin == null) 0 else coin.width + 12.dp.roundToPx()
        val endSpace =
            when {
                coin == null -> 0
                isWide -> 12.dp.roundToPx()
                else -> 20.dp.roundToPx()
            }
        val words =
            measurables[0].measure(
                constraints.copy(
                    minWidth = 0,
                    maxWidth = (constraints.maxWidth - coinSpace - endSpace).coerceAtLeast(0),
                    minHeight = 0,
                ),
            )
        val whole = coinSpace + words.width + endSpace
        val least = coin?.width ?: whole
        val width = constraints.constrainWidth(least + ((whole - least) * room).roundToInt())
        val height = maxOf(words.height, coin?.height ?: 0)
        layout(width, height) {
            val middle = (width - words.width) / 2
            val middleOfRest = coinSpace + (width - coinSpace - endSpace - words.width) / 2
            coin?.placeRelative(0, (height - coin.height) / 2)
            words.placeRelative(
                x =
                    when {
                        !isWide -> coinSpace
                        middle >= coinSpace -> middle
                        else -> middleOfRest
                    },
                y = (height - words.height) / 2,
            )
        }
    }
}

@Composable
private fun Coin(
    @DrawableRes icon: Int,
    interactions: InteractionSource,
    enabled: Boolean,
    isBusy: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val off = LocalContentColor.current
    Box(
        modifier =
            Modifier.size(MainHeight - CoinGap * 2)
                .clip(SelkieShapes.Pill)
                .background(
                    if (enabled || isBusy) colors.onPrimary else off.copy(alpha = 0.12f),
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (isBusy) {
            Loading(Modifier.size(38.dp))
            return@Box
        }
        LivelyIcon(
            icon = icon,
            interactions = interactions,
            modifier = Modifier.size(26.dp),
            tint = if (enabled) colors.primary else off,
            room = 11.dp,
        )
    }
}

/**
 * The usual color of a button that is off lets the list below shine through.
 *
 * @param isBusy whether it cannot be pressed only because it is already doing what it says
 */
@Composable
private fun mainColors(isBusy: Boolean): ButtonColors {
    val colors = MaterialTheme.colorScheme
    if (isBusy) {
        return ButtonDefaults.buttonColors(
            disabledContainerColor = colors.primaryContainer,
            disabledContentColor = colors.onPrimaryContainer,
        )
    }
    return ButtonDefaults.buttonColors(
        disabledContainerColor =
            ButtonDefaults.buttonColors().disabledContainerColor.compositeOver(colors.inset),
    )
}

internal val MainHeight = 64.dp
private val CoinGap = 8.dp
