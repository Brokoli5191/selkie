package app.brokoli5191.selkie.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.icon.LivelyIcon
import app.brokoli5191.selkie.ui.theme.Cookie
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.card

/**
 * An icon on a large cookie, for a page that has nothing else to show. It moves once when somebody
 * comes to the page.
 *
 * @param isDone for something that has gone well: the cookie jumps up with a wave around it
 */
@Composable
fun Sign(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    isDone: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val jump = LocalMotion.current.jumping<Float>(stiffness = 250f)
    var isNew by rememberSaveable { mutableStateOf(true) }
    val jumps = isDone && isNew && LocalMotion.current == Motion.Full
    val height = remember { Animatable(if (jumps) 0f else 1f) }
    val wave = remember { Animatable(if (jumps) 0f else 1f) }
    LaunchedEffect(height) { height.animateTo(1f, jump) }
    LaunchedEffect(wave) {
        wave.animateTo(1f, tween(durationMillis = 900, delayMillis = 100, easing = EaseOut))
    }
    LaunchedEffect(Unit) { isNew = false }
    Box(
        modifier =
            modifier
                .size(size)
                .drawBehind {
                    val share = wave.value
                    if (share in 0.01f..0.99f) {
                        drawCircle(
                            color = colors.primary,
                            radius = this.size.minDimension * (0.45f + 0.4f * share),
                            alpha = 0.4f * (1f - share),
                        )
                    }
                }
                .graphicsLayer {
                    scaleX = height.value
                    scaleY = height.value
                    rotationZ = -60f * (1f - height.value)
                }
                .background(if (isDone) colors.primary else colors.card, Cookie),
        contentAlignment = Alignment.Center,
    ) {
        LivelyIcon(
            icon = icon,
            interactions = null,
            modifier =
                Modifier.size(size * 0.43f).graphicsLayer {
                    // Only the cookie comes rolling in.
                    rotationZ = 60f * (1f - height.value)
                },
            tint = if (isDone) colors.onPrimary else colors.primary,
            room = size * 0.2f,
            isNew = isNew,
        )
    }
}
