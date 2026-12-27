package app.brokoli5191.selkie.ui.navigation

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.selkie.ui.component.ignoringTaps
import app.brokoli5191.selkie.ui.component.rememberIsNew
import kotlin.coroutines.cancellation.CancellationException

/** A new page comes in from the side, just far enough to show the direction. */
internal fun MotionScheme.openPage(reading: LayoutDirection): EnterTransition =
    slideInHorizontally(defaultSpatialSpec<IntOffset>().endingAt(1)) { reading.ahead(it / 8) } +
        fadeIn(defaultEffectsSpec())

/** The page below stays where it is. */
internal fun MotionScheme.coverPage(): ExitTransition = fadeOut(fastEffectsSpec())

internal fun MotionScheme.uncoverPage(): EnterTransition = fadeIn(defaultEffectsSpec())

/**
 * The page has faded out long before it has gone all the way. As long as it moves it still takes
 * the taps that are meant for the page below, so it stops a little earlier.
 */
internal fun MotionScheme.closePage(reading: LayoutDirection): ExitTransition =
    slideOutHorizontally(defaultSpatialSpec<IntOffset>().endingAt(24)) { reading.ahead(it / 8) } +
        fadeOut(fastEffectsSpec())

/** Where people read from right to left, the next page lies on the left. */
private fun LayoutDirection.ahead(distance: Int): Int =
    if (this == LayoutDirection.Ltr) distance else -distance

/**
 * The same spring, but it ends as soon as only this [distance] is left, in pixels. Usually that is
 * a hundredth of one, for which it needs twice the time.
 */
private fun FiniteAnimationSpec<IntOffset>.endingAt(distance: Int): FiniteAnimationSpec<IntOffset> =
    if (this is SpringSpec) spring(dampingRatio, stiffness, IntOffset(distance, distance)) else this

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
    val reading = LocalLayoutDirection.current
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (targetState == null) motion.uncoverPage() togetherWith motion.closePage(reading)
            else motion.openPage(reading) togetherWith motion.coverPage()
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
        Modifier.fillMaxSize().ignoringTaps(rememberIsNew()).graphicsLayer {
            val scale = 1f - (1f - PULLED_BACK) * pull.value
            scaleX = scale
            scaleY = scale
        },
    ) {
        content()
    }
}
