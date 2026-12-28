package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.inset

/**
 * What a screen is there for. It has the dog-ear, so there is only one of it in view, either this
 * one or a [MainSplitButton].
 */
@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    Button(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onClick()
        },
        shapes = SelkieShapes.MainAction,
        modifier = modifier.heightIn(min = MainHeight),
        enabled = enabled,
        colors = mainColors(),
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
    ) {
        MainLabel(text, icon)
    }
}

/**
 * A [MainButton] with a second part for other ways to do the same.
 *
 * @param isOpen whether the other ways are in view
 * @param moreLabel what a screen reader says about the second part
 * @param enabled whether the first part can be pressed. The other ways are always there.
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
    val haptics = LocalHapticFeedback.current
    SplitRow(modifier) {
        SplitButtonDefaults.LeadingButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            },
            enabled = enabled,
            shapes = SelkieShapes.MainActionStart,
            colors = mainColors(),
            contentPadding = PaddingValues(start = 28.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
        ) {
            MainLabel(text, icon)
        }
        SplitButtonDefaults.TrailingButton(
            checked = isOpen,
            onCheckedChange = onOpenChange,
            modifier =
                Modifier.semantics {
                    contentDescription = moreLabel
                    role = Role.DropdownList
                },
            shapes = SelkieShapes.MainActionEnd,
            colors = mainColors(),
            contentPadding = PaddingValues(0.dp),
        ) {
            val turn by
                animateFloatAsState(
                    targetValue = if (isOpen) 180f else 0f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                )
            Icon(
                painterResource(R.drawable.ic_keyboard_arrow_down),
                contentDescription = null,
                modifier = Modifier.graphicsLayer { rotationZ = turn },
            )
        }
    }
}

/** Makes the second part as high as the first one, which can have several lines. */
@Composable
private fun SplitRow(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { (first, second), constraints ->
        val space = SplitButtonDefaults.Spacing.roundToPx()
        val secondWidth = 72.dp.roundToPx()
        val firstWidth = constraints.maxWidth - space - secondWidth
        val firstPart =
            first.measure(
                Constraints(
                    minWidth = firstWidth,
                    maxWidth = firstWidth,
                    minHeight = MainHeight.roundToPx(),
                ),
            )
        val secondPart = second.measure(Constraints.fixed(secondWidth, firstPart.height))
        layout(constraints.maxWidth, firstPart.height) {
            firstPart.placeRelative(0, 0)
            secondPart.placeRelative(firstWidth + space, 0)
        }
    }
}

@Composable
private fun RowScope.MainLabel(text: String, @DrawableRes icon: Int?) {
    if (icon != null) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
    }
    val style = MaterialTheme.typography.titleMedium
    Text(
        text = text,
        modifier = Modifier.weight(1f, fill = false),
        autoSize = style.wholeWords,
        style = style,
    )
}

/** The usual color of a button that is off lets the list below shine through. */
@Composable
private fun mainColors(): ButtonColors {
    val colors = MaterialTheme.colorScheme
    return ButtonDefaults.buttonColors(
        disabledContainerColor =
            ButtonDefaults.buttonColors().disabledContainerColor.compositeOver(colors.inset),
    )
}

internal val MainHeight = 64.dp
