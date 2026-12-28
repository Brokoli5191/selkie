package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.LocalMotion
import app.brokoli5191.selkie.ui.theme.Motion
import app.brokoli5191.selkie.ui.theme.screen

/**
 * A screen that is one list. Its title is large and stands above the list. When that scrolls, the
 * title becomes smaller and moves into the bar at the top. Without a way back it stands there from
 * the beginning.
 *
 * @param subtitle one short sentence below the title
 * @param mainAction the one thing to do here, usually a [MainButton]
 * @param navigation something else than the arrow of [onBack], for example to end a selection
 * @param bar takes the place of the title in both sizes, for example a field to search in
 */
@Composable
fun Screen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    mainAction: (@Composable () -> Unit)? = null,
    snackbars: SnackbarHostState? = null,
    listState: LazyListState = rememberLazyListState(),
    navigation: @Composable () -> Unit = { if (onBack != null) BackAction(onBack) },
    mainActionPosition: FabPosition = FabPosition.End,
    bar: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val isAtTop = onBack == null && bar == null
    val way = remember(listState, isAtTop) { TitleWay(listState, isInBar = isAtTop) }
    ScreenFrame(
        title = title,
        modifier = modifier,
        onBack = onBack,
        mainAction = mainAction,
        snackbars = snackbars,
        mainActionPosition = mainActionPosition,
        bar = bar ?: { TitleBar(title, navigation, actions, way) },
    ) { padding ->
        // TalkBack scrolls a row to the edge of the list, whatever lies on top of it there. So the
        // list ends at the keyboard, and it begins below the bar if there is nothing to see behind.
        val top = padding.calculateTopPadding()
        val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        val bottom = padding.calculateBottomPadding() - keyboard + 24.dp
        Covered(top = if (isAtTop) top else 0.dp, bottom = bottom) { uncovered ->
            LazyColumn(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(top = if (isAtTop) 0.dp else top, bottom = keyboard),
                state = listState,
                contentPadding = padding.forList(if (isAtTop) top - BarHeight else 0.dp, bottom),
                flingBehavior =
                    if (bar == null) titleFling(way) else ScrollableDefaults.flingBehavior(),
            ) {
                uncovered.list(this).run {
                    if (bar == null) {
                        item(key = Title, contentType = Title) { BelowTitle(way, subtitle) }
                    }
                    content()
                }
            }
        }
    }
}

/** Leaves the space free where the bar draws the large title. */
@Composable
private fun BelowTitle(way: TitleWay, subtitle: String?) {
    Column(Modifier.padding(bottom = TitleGap)) {
        Spacer(
            Modifier.layout { measurable, constraints ->
                val space = measurable.measure(constraints.copy(minHeight = 0))
                layout(space.width, way.room) {}
            },
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                modifier =
                    Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp).graphicsLayer {
                        // It is gone before the edge of the bar would cut it off.
                        alpha = (way.distanceBelow / 32.dp.toPx()).coerceIn(0f, 1f)
                    },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** What a list does when the finger lets go of it. */
@Composable
private fun titleFling(way: TitleWay): FlingBehavior {
    if (LocalMotion.current != Motion.Full) return ScrollableDefaults.flingBehavior()
    val motion = MaterialTheme.motionScheme
    val limit = with(LocalDensity.current) { 240.dp.toPx() }
    if (!way.isInBar) {
        LaunchedEffect(way, motion) { way.swingOnArrival(motion.fastSpatialSpec(), limit) }
    }
    val decay = rememberSplineBasedDecay<Float>()
    return remember(way, decay, motion) { TitleFling(way, decay, motion.defaultSpatialSpec()) }
}

/**
 * The bar at the top, the main action and the messages of a screen, around a content that is not
 * just a list.
 *
 * The padding for the content leaves the space free that the main action takes.
 *
 * @param navigation something else than the arrow of [onBack]
 * @param bar takes the place of the usual one and keeps clear of the edges of the window itself
 */
@Composable
fun ScreenFrame(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    mainAction: (@Composable () -> Unit)? = null,
    snackbars: SnackbarHostState? = null,
    navigation: @Composable () -> Unit = { if (onBack != null) BackAction(onBack) },
    mainActionPosition: FabPosition = FabPosition.End,
    bar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val density = LocalDensity.current
    var mainActionHeight by remember { mutableStateOf(MainHeight) }
    Scaffold(
        modifier = modifier,
        topBar = bar ?: { TitleBar(title, navigation, actions) },
        floatingActionButton = {
            if (mainAction != null) {
                // One that is as wide as the window would start outside of it.
                val start = if (mainActionPosition == FabPosition.End) MainMargin * 2 else 0.dp
                Box(
                    Modifier.padding(start = start).onSizeChanged {
                        // One that only shows up at times keeps its space, or the list would jump.
                        mainActionHeight =
                            with(density) { it.height.toDp() }.coerceAtLeast(MainHeight)
                    },
                ) {
                    mainAction()
                }
            }
        },
        floatingActionButtonPosition = mainActionPosition,
        snackbarHost = { snackbars?.let { Messages(it) } },
        containerColor = MaterialTheme.colorScheme.screen,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        content(if (mainAction == null) padding else padding.above(MainMargin + mainActionHeight))
    }
}

/** What the usual [Scaffold] keeps free around the main action. */
private val MainMargin = 16.dp

@Composable
private fun PaddingValues.above(height: Dp): PaddingValues {
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = calculateStartPadding(direction),
        top = calculateTopPadding(),
        end = calculateEndPadding(direction),
        bottom = calculateBottomPadding() + height,
    )
}

@Composable
fun BackAction(onBack: () -> Unit) {
    IconAction(R.drawable.ic_arrow_back, stringResource(R.string.back), onClick = onBack)
}

/** Takes the place of [BackAction] as long as something is chosen. */
@Composable
fun EndSelectionAction(onEnd: () -> Unit) {
    IconAction(R.drawable.ic_close, stringResource(R.string.end_selection), onClick = onEnd)
}

private const val Title = "title"

/** Keeps rows readable on a wide screen, while the list still scrolls from edge to edge. */
@Composable
private fun PaddingValues.forList(top: Dp, bottom: Dp): PaddingValues {
    val direction = LocalLayoutDirection.current
    val margin = contentMargin()
    return PaddingValues(
        start = calculateStartPadding(direction) + margin,
        top = top,
        end = calculateEndPadding(direction) + margin,
        bottom = bottom,
    )
}

/** Free space beside the content of a screen. */
@Composable
fun contentMargin(): Dp {
    val width = LocalWindowInfo.current.containerDpSize.width
    return ((width - 680.dp) / 2).coerceAtLeast(16.dp)
}
