package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.brokoli5191.selkie.ui.theme.LocalMotion

/**
 * One small thing takes the place of another one: the old one shrinks, and the new one jumps in.
 */
@Composable
internal fun <T> Exchange(
    shown: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val jump = LocalMotion.current.jumping<Float>()
    AnimatedContent(
        targetState = shown,
        modifier = modifier,
        transitionSpec = {
            (scaleIn(jump, initialScale = 0.4f) + fadeIn(motion.fastEffectsSpec()))
                .togetherWith(
                    scaleOut(motion.fastSpatialSpec(), targetScale = 0.4f) +
                        fadeOut(motion.fastEffectsSpec()),
                )
                .using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.Center,
    ) {
        content(it)
    }
}

/** The new one pushes the old one out, from below if it is more and from above if it is less. */
internal fun AnimatedContentTransitionScope<*>.rolls(
    motion: MotionScheme,
    isGrowing: Boolean,
): ContentTransform {
    val direction = if (isGrowing) 1 else -1
    return (slideInVertically(motion.fastSpatialSpec()) { it * direction } +
            fadeIn(motion.fastEffectsSpec()))
        .togetherWith(
            slideOutVertically(motion.fastSpatialSpec()) { -it * direction } +
                fadeOut(motion.fastEffectsSpec()),
        )
        .using(SizeTransform(clip = false) { _, _ -> motion.fastSpatialSpec() })
}
