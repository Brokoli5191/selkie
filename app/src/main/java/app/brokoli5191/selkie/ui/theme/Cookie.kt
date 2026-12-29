package app.brokoli5191.selkie.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A circle with a wavy edge. It is what Selkie takes for something that has gone well. */
internal object Cookie : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline =
        Outline.Generic(Path().apply { becomeCookie(size.center, size.minDimension / 2, 1f) })
}

/** @param waves 0 for a circle, 1 for a [Cookie], and a spring may go beyond both */
internal fun Path.becomeCookie(center: Offset, radius: Float, waves: Float) {
    rewind()
    for (step in 0 until CORNERS) {
        val angle = 2 * PI.toFloat() * step / CORNERS
        val reach = radius * (1f - 0.055f * waves * (1f + cos(9 * angle)))
        val x = center.x + reach * cos(angle)
        val y = center.y + reach * sin(angle)
        if (step == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** So many that nobody sees them. */
private const val CORNERS = 180
