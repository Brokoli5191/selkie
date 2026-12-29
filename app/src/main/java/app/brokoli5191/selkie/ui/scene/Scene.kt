package app.brokoli5191.selkie.ui.scene

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A picture in the colors of the theme that lives a little: the sea moves, the seal blinks, and it
 * hops if somebody taps it. A screen reader passes over it, so it must not say anything that stands
 * nowhere else.
 *
 * @param shape what is cut out of the picture
 * @param move where the app wants a part of the picture to be. It runs again for every frame in
 *   which something moves, and never during a composition.
 */
@Composable
fun Scene(
    picture: Picture,
    modifier: Modifier = Modifier,
    shape: Shape = SelkieShapes.Card,
    move: PartMove.(part: String) -> Unit = {},
) {
    val resources = LocalResources.current
    val drawing = remember(picture) { Drawings.get(picture, resources) }
    val painter = remember(drawing) { DrawingPainter(drawing) }
    val colors by rememberSceneColors()
    val seconds = rememberSeconds()
    val hop = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val canHop = LocalMotion.current == Motion.Full
    val currentMove by rememberUpdatedState(move)
    Spacer(
        modifier
            .aspectRatio(drawing.size.width / drawing.size.height)
            .clip(shape)
            .pointerInput(canHop) {
                if (canHop) {
                    detectTapGestures {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        scope.launch { hop.animateTo(0f, HopSpring, initialVelocity = HOP_SPEED) }
                    }
                }
            }
            .drawBehind {
                scale(size.width / drawing.size.width, pivot = Offset.Zero) {
                    with(painter) { draw(colors, seconds.floatValue, hop.value, currentMove) }
                }
            },
    )
}

/** Goes from the old colors to the new ones when the theme changes, about as fast as a cloud. */
@Composable
private fun rememberSceneColors(): State<SceneColors> {
    val scheme = MaterialTheme.colorScheme
    val target = remember(scheme) { scheme.sceneColors() }
    val shown = remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val start = shown.value
        if (start !== target) {
            Animatable(0f).animateTo(1f, tween(FADE_MILLIS)) {
                shown.value = start.fadeTo(target, value)
            }
        }
    }
    return shown
}

/**
 * How long the picture has been moving. If the user does not want animations, it stands still as it
 * was drawn.
 */
@Composable
private fun rememberSeconds(): FloatState {
    val seconds = remember { mutableFloatStateOf(0f) }
    if (LocalMotion.current == Motion.Full) {
        LaunchedEffect(seconds) {
            seconds.floatValue = 0f
            var last = withInfiniteAnimationFrameMillis { it }
            while (true) {
                delay(PAUSE_MILLIS)
                withInfiniteAnimationFrameMillis {
                    seconds.floatValue += (it - last) / 1000f
                    last = it
                }
            }
        }
        return seconds
    }
    return Still
}

private val Still = mutableFloatStateOf(0f)

/**
 * Between two frames. Slow waves look the same with 30 of them in a second as with 120, and the
 * phone needs far less power.
 */
private const val PAUSE_MILLIS = 25L

private const val FADE_MILLIS = 700

private val HopSpring = spring<Float>(dampingRatio = 0.45f, stiffness = 180f)

/** In units of a drawing in a second. It takes the seal up by about ten of them. */
private const val HOP_SPEED = 230f
