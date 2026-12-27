package app.brokoli5191.selkie.ui.navigation

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.coroutines.cancellation.CancellationException

/** A new page comes in from the side, just far enough to show the direction. */
internal fun MotionScheme.openPage(): EnterTransition =
    slideInHorizontally(defaultSpatialSpec()) { it / 8 } + fadeIn(defaultEffectsSpec())

/** The page below stays where it is. */
internal fun MotionScheme.coverPage(): ExitTransition = fadeOut(fastEffectsSpec())

internal fun MotionScheme.uncoverPage(): EnterTransition = fadeIn(defaultEffectsSpec())

internal fun MotionScheme.closePage(): ExitTransition =
    slideOutHorizontally(defaultSpatialSpec()) { it / 8 } + fadeOut(fastEffectsSpec())

/** How small a page gets while a finger pulls it back. */
internal const val PULLED_BACK = 0.9f

/**
 * Pages that lie on top of everything else in a window and do not belong to the navigation.
 *
 * @param page null if there is nothing to show. The last page stays as it is while it leaves.
 * @param key pages with the same key are the same one with other content
 */
@Composable
internal fun <T : Any> OverlayPages(
    page: T?,
    key: (T) -> Any,
    onBack: () -> Unit,
    content: @Composable (T) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (targetState == null) motion.uncoverPage() togetherWith motion.closePage()
            else motion.openPage() togetherWith motion.coverPage()
        },
        contentKey = { it?.let(key) },
    ) { shown ->
        if (shown != null) PullablePage(onBack) { content(shown) }
    }
}

/** Gets smaller while a finger pulls it back. */
@Composable
private fun PullablePage(onBack: () -> Unit, content: @Composable () -> Unit) {
    val pull = remember { Animatable(0f) }
    PredictiveBackHandler { events ->
        try {
            events.collect { pull.snapTo(it.progress) }
            onBack()
        } catch (e: CancellationException) {
            pull.animateTo(0f)
            throw e
        }
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val scale = 1f - (1f - PULLED_BACK) * pull.value
            scaleX = scale
            scaleY = scale
        },
    ) {
        content()
    }
}
