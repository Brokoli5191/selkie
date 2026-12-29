package app.brokoli5191.selkie.ui.navigation

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.HostDefaultKey
import androidx.compose.runtime.HostDefaultProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LocalHostDefaultProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationEventDispatcherOwnerHostDefaultKey
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.isDark
import app.brokoli5191.selkie.ui.theme.screen

/**
 * Pages on top of each other. A new one slides in from the side. Whoever goes back pushes it out
 * there again and sees what lies below, and a finger that pulls it can still change its mind.
 *
 * @param canGoBack whether the page at the top can go
 * @param onPull called when a finger begins to pull the page at the top
 * @param onRest called when everything lies still again
 */
@Composable
internal fun <T : Any> PagePile(
    state: PagePileState<T>,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onPull: () -> Unit = {},
    onRest: () -> Unit = {},
    content: @Composable (T) -> Unit,
) {
    val motion = LocalMotion.current
    val scheme = MaterialTheme.motionScheme
    val spec by
        rememberUpdatedState<FiniteAnimationSpec<Float>>(
            when (motion) {
                Motion.Full -> scheme.slowSpatialSpec()
                Motion.Reduced -> scheme.defaultEffectsSpec()
                Motion.None -> snap()
            },
        )
    // The last one that comes is asked first, so this has to come after what it lies on.
    if (canGoBack) {
        @Suppress("NoCollectCallFound") // pull() collects them.
        PredictiveBackHandler { events ->
            state.pull(events, canMove = motion != Motion.None, onPull, onBack)
        }
    }
    Box(Modifier.fillMaxSize()) {
        state.visible.forEach { item ->
            key(item) {
                DisposableEffect(item) {
                    item.isShown = true
                    onDispose { item.isShown = false }
                }
                Sliding(state, item) { content(item.content) }
                LaunchedEffect(item) { state.keepMoving(item) { spec } }
            }
        }
    }
    LaunchedEffect(state.changes, state.isAtRest) { if (state.isAtRest) onRest() }
}

/** An [item] at the place where it is right now, which only its layer knows. */
@Composable
private fun <T : Any> Sliding(
    state: PagePileState<T>,
    item: PileItem<T>,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val travels = LocalMotion.current == Motion.Full
    // Where people read from right to left, the next page lies on the left.
    val ahead = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val way = item.way.value.coerceAtLeast(0f)
                if (travels) {
                    translationX = ahead * size.width * (way - state.coverOf(item) * SHIFT)
                    if (way > 0f) {
                        shape = SelkieShapes.page(lift = way * 8)
                        clip = true
                    }
                } else {
                    alpha = 1f - way
                }
            }
            .then(if (item.isLeaving) Modifier.outOfReach() else Modifier)
            .fill(colors.screen, ahead),
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                // The page stops at the edge of the window, and only what is on it swings further.
                if (travels) {
                    translationX = ahead * size.width * item.way.value.coerceAtMost(0f)
                }
            },
        ) {
            // Only the page at the top hears that somebody wants to go back.
            val back = rememberNavigationEventDispatcherOwner(enabled = state.top === item)
            val window = LocalHostDefaultProvider.current
            val page = remember(window, back) { PageInWindow(window, back) }
            CompositionLocalProvider(LocalHostDefaultProvider provides page, content = content)
        }
        if (travels) {
            val shade = if (colors.isDark) 0.5f else 0.2f
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        alpha = state.coverOf(item) * shade
                        // Otherwise it ends where the page does.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .fill(colors.scrim, ahead),
            )
        }
    }
}

/**
 * Gives a page all that it asks its [window] for, only that it hears through [back] that somebody
 * goes back. A sheet or a dialog above the page has a window of its own and asks that one. With a
 * `LocalNavigationEventDispatcherOwner` it would listen to the page, and nobody could go back.
 */
private class PageInWindow(
    private val window: HostDefaultProvider,
    private val back: NavigationEventDispatcherOwner,
) : HostDefaultProvider {
    @Suppress("UNCHECKED_CAST")
    override fun <T> getHostDefault(key: HostDefaultKey<T>): T =
        if (key == NavigationEventDispatcherOwnerHostDefaultKey) back as T
        else window.getHostDefault(key)
}

/** How far a page moves aside for the one that covers it, as a part of its width. */
private const val SHIFT = 0.25f

/**
 * Also fills the place that a page leaves when it moves aside. It can be seen next to the round
 * corners of the one that covers it, and behind it is nothing but the window in colors of its own.
 */
private fun Modifier.fill(color: Color, ahead: Int): Modifier = drawBehind {
    val gap = size.width * SHIFT
    drawRect(
        color = color,
        topLeft = Offset(if (ahead < 0) -gap else 0f, 0f),
        size = size.copy(width = size.width + gap),
    )
}

/** For a page that is on its way out. Nobody means it any more who touches the screen. */
private fun Modifier.outOfReach(): Modifier = clearAndSetSemantics {}
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }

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
    val state = remember {
        PagePileState(key).apply { show(listOfNotNull(page), isStill = true) }
    }
    // Right away and not in an effect, or whatever somebody types there would come a frame late.
    state.show(listOfNotNull(page))
    PagePile(state, canGoBack = page != null, onBack = onBack, content = content)
}
