package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.inset

/** The three colors of a theme, for things of the same kind that somebody has to tell apart. */
enum class Tint(
    internal val container: (ColorScheme) -> Color,
    internal val content: (ColorScheme) -> Color,
) {
    First(ColorScheme::primaryContainer, ColorScheme::onPrimaryContainer),
    Second(ColorScheme::secondaryContainer, ColorScheme::onSecondaryContainer),
    Third(ColorScheme::tertiaryContainer, ColorScheme::onTertiaryContainer),
}

/**
 * An icon that lies on a coin.
 *
 * @param interactions those of the row that it stands on, if it is to answer when somebody taps it
 * @param isOn a coin that is off has no color and is a little smaller. It answers when that
 *   changes.
 */
@Composable
fun RoundIcon(
    @DrawableRes icon: Int,
    tint: Tint,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    interactions: InteractionSource? = null,
    isOn: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val container by
        animateColorAsState(
            targetValue = if (isOn) tint.container(colors) else colors.inset,
            animationSpec = motion.defaultEffectsSpec(),
        )
    val scale by animateFloatAsState(if (isOn) 1f else 0.9f, motion.defaultSpatialSpec())
    Box(
        modifier =
            modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(SelkieShapes.Pill)
                .drawBehind { drawRect(container) },
        contentAlignment = Alignment.Center,
    ) {
        LivelyIcon(
            icon = icon,
            interactions = interactions,
            modifier = Modifier.size(size * 0.55f),
            tint = if (isOn) tint.content(colors) else LocalContentColor.current,
            room = size * 0.225f,
            about = isOn,
        )
    }
}
