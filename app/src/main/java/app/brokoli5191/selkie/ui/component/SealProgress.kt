package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.nextColors
import app.brokoli5191.selkie.ui.theme.turnedInto

/**
 * The same as [DownloadProgress] for the one download that everybody looks at: the seal of the app
 * swims where the wave ends. As long as nobody can say how much is there, it swims to and fro.
 *
 * @param fraction from 0 to 1, or null while nobody can say
 * @param isFinishing whether everything is there and only has to be put together
 */
@Composable
fun SealProgress(fraction: Float?, modifier: Modifier = Modifier, isFinishing: Boolean = false) {
    val moves = LocalMotion.current == Motion.Full
    val isUnknown = fraction == null || isFinishing
    val share by gliding(if (isFinishing) 1f else fraction)
    val search by
        animateFloatAsState(
            targetValue = if (isUnknown && moves) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        )
    // It comes up once, and not again whenever somebody scrolls back to it.
    var hasEmerged by rememberSaveable { mutableStateOf(false) }
    val emergence = remember { Animatable(if (moves && !hasEmerged) 0f else 1f) }
    val buoyancy = LocalMotion.current.jumping<Float>(stiffness = 200f)
    LaunchedEffect(emergence) {
        hasEmerged = true
        emergence.animateTo(1f, buoyancy)
    }
    val seconds = rememberSwimmingSeconds(moves)
    val swimmer = remember { Swimmer() }
    val colors = nextColors
    val look by turnedInto(remember(colors) { swimmerColors(colors) }, mix = ::mixed)
    Spacer(
        modifier
            .fillMaxWidth()
            .height(SWIMMER_HEIGHT.dp)
            .semantics {
                progressBarRangeInfo =
                    if (isUnknown) ProgressBarRangeInfo.Indeterminate
                    else ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
            }
            // The wave moves all the time, and nothing else has to be drawn again because of it.
            .graphicsLayer()
            .drawBehind {
                val isMirrored = layoutDirection == LayoutDirection.Rtl
                scale(if (isMirrored) -1f else 1f, 1f) {
                    scale(density, pivot = Offset.Zero) {
                        with(swimmer) {
                            draw(
                                width = size.width / density,
                                place = SwimmerPlace(share, search, isFinishing, emergence.value),
                                seconds = seconds.floatValue,
                                isWavy = moves,
                                colors = look,
                            )
                        }
                    }
                }
            },
    )
}

/** It stands still if the user does not want animations. */
@Composable
private fun rememberSwimmingSeconds(moves: Boolean): FloatState {
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(seconds, moves) {
        if (!moves) return@LaunchedEffect
        var last = withInfiniteAnimationFrameMillis { it }
        while (true) {
            withInfiniteAnimationFrameMillis {
                seconds.floatValue += (it - last) / 1000f
                last = it
            }
        }
    }
    return seconds
}
