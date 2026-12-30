package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.theme.curves
import app.brokoli5191.selkie.ui.theme.onVeil
import app.brokoli5191.selkie.ui.theme.veil

/**
 * Whether something is chosen. The circle fills from its middle, and then the check mark is written
 * into it. It only shows that, and what it stands on answers to a tap.
 *
 * @param isOnPicture it can be seen on every picture, whether that is light or dark
 */
@Composable
fun CheckCircle(
    isChecked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isOnPicture: Boolean = false,
) = CheckCircle(ToggleableState(isChecked), modifier, enabled, isOnPicture)

/** The same for several things of which only some may be chosen. Then there is a line in it. */
@Composable
fun CheckCircle(
    state: ToggleableState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isOnPicture: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val motion = curves
    val isEmpty = state == ToggleableState.Off
    val filled by animateFloatAsState(if (isEmpty) 0f else 1f, LocalMotion.current.jumping())
    val written by animateFloatAsState(if (isEmpty) 0f else 1f, motion.slowSpatialSpec())
    val flat by
        animateFloatAsState(
            targetValue = if (state == ToggleableState.Indeterminate) 1f else 0f,
            animationSpec = LocalMotion.current.rearranging(),
        )
    val pale = colors.onSurface.copy(alpha = 0.38f)
    val ring =
        when {
            isOnPicture -> colors.onVeil
            enabled -> colors.onSurfaceVariant
            else -> pale
        }
    val circle = if (enabled) colors.primary else pale
    val mark = if (enabled) colors.onPrimary else colors.card
    Spacer(
        modifier.size(24.dp).drawBehind {
            val radius = 11.dp.toPx()
            val width = 2.dp.toPx()
            if (filled < 1f) {
                // Lighter than behind a text, or else the empty circle would look like a full one.
                // On a
                // white picture, the ring still has a contrast of 3 to 1.
                if (isOnPicture) drawCircle(colors.veil.copy(alpha = 0.45f), radius)
                drawCircle(ring, radius - width / 2, style = Stroke(width))
            }
            if (filled > 0f) drawCircle(circle, radius * filled)
            val start = lerp(Tick.start, Dash.start, flat) * size.width
            val corner = lerp(Tick.corner, Dash.corner, flat) * size.width
            val end = lerp(Tick.end, Dash.end, flat) * size.width
            // The pen is slower than the circle, so that nobody misses it.
            val down = (written / 0.4f).coerceIn(0f, 1f)
            val up = ((written - 0.4f) / 0.6f).coerceIn(0f, 1f)
            if (down > 0f && !(isEmpty && filled < 0.5f)) {
                drawLine(mark, start, lerp(start, corner, down), width, StrokeCap.Round)
                if (up > 0f) drawLine(mark, corner, lerp(corner, end, up), width, StrokeCap.Round)
            }
        },
    )
}

private class Mark(val start: Offset, val corner: Offset, val end: Offset)

/** In shares of the whole size. */
private val Tick = Mark(Offset(0.3f, 0.51f), Offset(0.44f, 0.65f), Offset(0.71f, 0.37f))
private val Dash = Mark(Offset(0.32f, 0.5f), Offset(0.5f, 0.5f), Offset(0.68f, 0.5f))
