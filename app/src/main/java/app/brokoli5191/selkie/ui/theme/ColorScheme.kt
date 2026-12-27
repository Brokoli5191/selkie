package app.brokoli5191.selkie.ui.theme

import androidx.compose.ui.graphics.Color
import io.material.hct.Hct

fun Color.applyOpacity(enabled: Boolean): Color = if (enabled) this else copy(alpha = 0.62f)

/** A color for the label of something with this hash code. */
fun Int.generateLabelColor(): Color =
    Color(Hct.from(hue = (this % 360).toDouble(), chroma = 36.0, tone = 80.0).toInt())
