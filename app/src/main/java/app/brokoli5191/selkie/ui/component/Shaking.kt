package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion

/** Says no like a head, once for each time that [isWrong] becomes true. */
@Composable
internal fun Modifier.shaking(isWrong: Boolean): Modifier {
    val aside = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    val canShake = LocalMotion.current == Motion.Full
    // What was wrong before the page came up is no news.
    var wasWrong by remember { mutableStateOf(isWrong) }
    LaunchedEffect(isWrong) {
        val isNew = isWrong && !wasWrong
        wasWrong = isWrong
        if (isNew) haptics.performHapticFeedback(HapticFeedbackType.Reject)
        // Whoever corrects it at once interrupts this, and then the rest of the way is left.
        aside.animateTo(0f, Shake, initialVelocity = if (isNew && canShake) 500f else 0f)
    }
    return graphicsLayer { translationX = aside.value.dp.toPx() }
}

private val Shake = spring<Float>(dampingRatio = 0.18f, stiffness = 1400f)
