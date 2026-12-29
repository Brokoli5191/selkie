package app.brokoli5191.selkie.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlin.coroutines.cancellation.CancellationException

/**
 * Lets the old colors fade into the new ones. They change everywhere at once, and without this it
 * would be like a flash.
 *
 * @param wanted those that the user has chosen. The same ones have to be the same object.
 * @param content is drawn in the old colors until there is a picture of them
 */
@Composable
internal fun FadingColors(
    wanted: ColorScheme,
    motion: Motion,
    content: @Composable (ColorScheme) -> Unit,
) {
    var shown by remember { mutableStateOf(wanted) }
    val layer = rememberGraphicsLayer()
    val fade = remember(layer) { Fade(layer) }
    LaunchedEffect(wanted, fade) {
        if (wanted === shown) return@LaunchedEffect
        if (motion != Motion.None) fade.keepWhatIsThere()
        shown = wanted
        // The first frame in new colors takes longer than others, and the fading waits for it.
        withFrameNanos {}
        fade.letGo(motion)
    }
    Box(Modifier.drawWithContent { with(fade) { drawFading() } }, propagateMinConstraints = true) {
        content(shown)
    }
}

/** A picture of the whole window that becomes paler until only the window itself is left. */
private class Fade(private val layer: GraphicsLayer) {
    private var isTaking by mutableStateOf(false)
    private var picture by mutableStateOf<ImageBitmap?>(null)
    private val strength = Animatable(0f)

    suspend fun keepWhatIsThere() {
        try {
            isTaking = true
            // It is drawn into the layer at the end of the first of these frames.
            repeat(2) { withFrameNanos {} }
            picture = layer.toImageBitmap()
            strength.snapTo(1f)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Then the colors change at once, as they do in every other app.
            picture = null
        } finally {
            isTaking = false
        }
    }

    suspend fun letGo(motion: Motion) {
        strength.animateTo(0f, motion.scheme.slowEffectsSpec())
        picture = null
    }

    fun ContentDrawScope.drawFading() {
        if (isTaking) {
            layer.record { this@drawFading.drawAll() }
            drawLayer(layer)
        } else {
            drawAll()
        }
    }

    private fun ContentDrawScope.drawAll() {
        drawContent()
        picture?.let { drawImage(it, alpha = strength.value) }
    }
}
