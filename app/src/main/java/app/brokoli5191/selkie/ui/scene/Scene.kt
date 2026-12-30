package app.brokoli5191.selkie.ui.scene

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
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
import app.brokoli5191.selkie.ui.theme.forDrawings
import app.brokoli5191.selkie.ui.theme.nextColors
import app.brokoli5191.selkie.ui.theme.turnedInto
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
    val moves = LocalMotion.current == Motion.Full
    val clock = rememberClock(moves)
    val hop = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentMove by rememberUpdatedState(move)
    Spacer(
        modifier
            .aspectRatio(drawing.size.width / drawing.size.height)
            .clip(shape)
            .pointerInput(clock) {
                if (moves) {
                    detectTapGestures {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        clock.tap()
                        // Whoever is in the air already does not get much higher.
                        val speed = HOP_SPEED * (1 - hop.value / MAX_HOP).coerceIn(0f, 1f)
                        scope.launch { hop.animateTo(0f, HopSpring, speed) }
                    }
                }
            }
            .drawBehind {
                val hopMove = HopMove(hop.value, pace = hop.velocity / HOP_SPEED)
                scale(size.width / drawing.size.width, pivot = Offset.Zero) {
                    with(painter) { draw(colors, clock, hopMove, currentMove) }
                }
            },
    )
}

/** The sun does not go down as fast as the rest of a page gets dark. */
@Composable
private fun rememberSceneColors(): State<SceneColors> {
    val scheme = nextColors
    val target = remember(scheme) { scheme.forDrawings().sceneColors() }
    return turnedInto(target, tween(FADE_MILLIS, easing = EaseInOut), SceneColors::fadeTo)
}

/** @param moves false if the picture stands still as it was drawn */
@Composable
private fun rememberClock(moves: Boolean): Clock {
    val clock = remember(moves) { Clock() }
    if (moves) {
        LaunchedEffect(clock) {
            var last = withInfiniteAnimationFrameMillis { it }
            while (true) {
                withInfiniteAnimationFrameMillis {
                    if (isWorthAFrame(it - last)) {
                        clock.goOn((it - last) / 1000f)
                        last = it
                    }
                }
            }
        }
    }
    return clock
}

/**
 * Whether a picture moves on after so many milliseconds. A screen that shows 120 frames in a second
 * gets something new with every second one. Nobody sees a difference, and the phone needs less
 * power. A pause of its own would miss a frame now and then, and the picture would jerk.
 */
internal fun isWorthAFrame(milliseconds: Long): Boolean = milliseconds >= 10

private const val FADE_MILLIS = 700

private val HopSpring = spring<Float>(dampingRatio = 0.4f, stiffness = 60f)

/** In units of a drawing in a second. It takes the seal up by about eleven of them. */
private const val HOP_SPEED = 140f

/** Much higher, and somebody would see where a seal ends that sits in the water. */
private const val MAX_HOP = 20f
