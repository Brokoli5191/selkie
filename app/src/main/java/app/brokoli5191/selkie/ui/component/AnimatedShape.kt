package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.selkie.ui.theme.SelkieShape

/** A shape that turns into [target] with the springs of the theme whenever that is another one. */
@Composable
fun animatedShape(target: SelkieShape): Shape {
    val shape = remember { ShapeInMotion(target) }
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(shape, target) { shape.turnInto(target) { it.animateTo(1f, spring) } }
    return shape
}

private class ShapeInMotion(start: SelkieShape) : Shape {
    private var from by mutableStateOf<CornerBasedShape>(start)
    private var to by mutableStateOf<CornerBasedShape>(start)
    private val progress = Animatable(1f)

    /** Starts with what is in view right now, also in the middle of another change. */
    suspend fun turnInto(target: SelkieShape, animate: suspend (Animatable<Float, *>) -> Unit) {
        if (target == to) return
        from = current()
        to = target
        progress.snapTo(0f)
        animate(progress)
    }

    // The layer that draws the shape notices when the progress changes, without a new composition.
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = current().createOutline(size, layoutDirection, density)

    private fun current(): CornerBasedShape =
        if (progress.value == 1f) to else from.lerp(to, progress.value) as CornerBasedShape
}
