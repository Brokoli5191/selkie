package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap

/**
 * On the thumb of a switch: a cross that turns into a check mark and back. Both of them are two
 * lines, so these only have to move a little.
 */
@Composable
internal fun SwitchMark(isOn: Boolean) {
    val color = LocalContentColor.current
    val way by
        animateFloatAsState(
            targetValue = if (isOn) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        )
    Spacer(
        Modifier.size(SwitchDefaults.IconSize).drawBehind {
            for ((cross, check) in Lines) {
                drawLine(
                    color = color,
                    start = lerp(cross.start, check.start, way) * size.width,
                    end = lerp(cross.end, check.end, way) * size.width,
                    strokeWidth = size.width * 0.1f,
                    cap = StrokeCap.Round,
                )
            }
        },
    )
}

private class Line(val start: Offset, val end: Offset)

/** The same as in `ic_close` and `ic_check`, in shares of their size. */
private val Lines =
    listOf(
        Line(Offset(0.27f, 0.27f), Offset(0.73f, 0.73f)) to
            Line(Offset(0.23f, 0.52f), Offset(0.4f, 0.69f)),
        Line(Offset(0.27f, 0.73f), Offset(0.73f, 0.27f)) to
            Line(Offset(0.4f, 0.69f), Offset(0.78f, 0.31f)),
    )
