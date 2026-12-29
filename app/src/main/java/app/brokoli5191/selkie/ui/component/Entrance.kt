package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion

/**
 * Lets the parts of a page come up one after the other when somebody sees it for the first time.
 * Whoever scrolls later finds everything in its place.
 */
@Stable
internal class Entrance(private val millis: Animatable<Float, AnimationVector1D>) {
    /** How much of its way a part has behind it, from 0 to 1. */
    fun shareOf(place: Int): Float = ((millis.value - place * STEP) / LENGTH).coerceIn(0f, 1f)

    internal companion object {
        const val STEP = 55
        const val LENGTH = 420

        /** Until the last of the parts is there that fit on a screen. */
        const val ALL = 12 * STEP + LENGTH
    }
}

/** @param place how many parts of the [entrance] come before this one */
internal fun Modifier.entering(entrance: Entrance, place: Int): Modifier = graphicsLayer {
    val share = entrance.shareOf(place)
    alpha = (share * 2).coerceAtMost(1f)
    translationY = (1f - EaseOutBack.transform(share)) * 48.dp.toPx()
}

@Composable
internal fun rememberEntrance(): Entrance {
    val moves = LocalMotion.current == Motion.Full
    var isOver by rememberSaveable { mutableStateOf(false) }
    val millis = remember {
        Animatable(if (moves && !isOver) 0f else Entrance.ALL.toFloat())
    }
    LaunchedEffect(millis) {
        isOver = true
        millis.animateTo(Entrance.ALL.toFloat(), tween(Entrance.ALL, easing = LinearEasing))
    }
    return remember(millis) { Entrance(millis) }
}
