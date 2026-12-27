package app.brokoli5191.selkie.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.FabPosition
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.dividingLongWords
import app.brokoli5191.selkie.ui.theme.hasLargeText
import app.brokoli5191.selkie.ui.theme.screen

/**
 * A screen that is one list. Its title is large and scrolls away with the list, then a small one
 * appears at the top. Without a way back the large one stands at the top itself.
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
    val showsSmallTitle by
        remember(listState, isAtTop) {
            derivedStateOf { if (isAtTop) listState.isMoved() else listState.isTitleGone() }
        }
    var actionsWidth by remember { mutableIntStateOf(0) }
    ScreenFrame(
        title = title,
        modifier = modifier,
        onBack = onBack,
        showsTitle = showsSmallTitle,
        isBarClear = isAtTop && !showsSmallTitle,
        actions = {
            Row(Modifier.onSizeChanged { actionsWidth = it.width }, content = actions)
        },
        mainAction = mainAction,
        snackbars = snackbars,
        navigation = navigation,
        mainActionPosition = mainActionPosition,
        bar = bar,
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
            ) {
                uncovered.list(this).run {
                    if (bar == null) {
                        item(key = Title, contentType = Title) {
                            LargeTitle(
                                title = title,
                                subtitle = subtitle,
                                isAtTop = isAtTop,
                                actionsWidth = with(LocalDensity.current) { actionsWidth.toDp() },
                            )
                        }
                    }
                    content()
                }
            }
        }
    }
}

/**
 * The bar at the top, the main action and the messages of a screen, around a content that is not
 * just a list.
 *
 * The padding for the content leaves the space free that the main action takes.
 *
 * @param showsTitle whether the title stands in the bar
 * @param isBarClear whether the content behind the bar can be seen
 * @param navigation something else than the arrow of [onBack]
 * @param bar takes the place of the usual one and keeps clear of the edges of the window itself
 */
@Composable
fun ScreenFrame(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    showsTitle: Boolean = true,
    isBarClear: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    mainAction: (@Composable () -> Unit)? = null,
    snackbars: SnackbarHostState? = null,
    navigation: @Composable () -> Unit = { if (onBack != null) BackAction(onBack) },
    mainActionPosition: FabPosition = FabPosition.End,
    bar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val background = MaterialTheme.colorScheme.screen
    val barColor = if (isBarClear) background.copy(alpha = 0f) else background
    val usualBar: @Composable () -> Unit = {
        TopAppBar(
            title = { SmallTitle(title, isVisible = showsTitle) },
            navigationIcon = navigation,
            actions = actions,
            windowInsets =
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = barColor,
                    scrolledContainerColor = barColor,
                ),
        )
    }
    val density = LocalDensity.current
    var mainActionHeight by remember { mutableStateOf(MainHeight) }
    Scaffold(
        modifier = modifier,
        topBar = bar ?: usualBar,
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
        containerColor = background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        content(if (mainAction == null) padding else padding.above(MainMargin + mainActionHeight))
    }
}

/** As wide as the cards, and as round as what lies in them. */
@Composable
private fun Messages(state: SnackbarHostState) {
    SnackbarHost(state) {
        Snackbar(it, Modifier.padding(horizontal = 4.dp), shape = SelkieShapes.Message)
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

@Composable
private fun SmallTitle(title: String, isVisible: Boolean) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(motion.defaultEffectsSpec()),
        exit = fadeOut(motion.fastEffectsSpec()),
    ) {
        val size = LocalTextStyle.current.fontSize
        val usualSize = size / LocalDensity.current.fontScale
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            // The bar has room for one line. A long title gives up some of its large letters.
            autoSize = if (hasLargeText) TextAutoSize.StepBased(usualSize, size) else null,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
        )
    }
}

/** @param actionsWidth what the actions in the bar need if the title stands beside them */
@Composable
private fun LargeTitle(title: String, subtitle: String?, isAtTop: Boolean, actionsWidth: Dp) {
    Column(
        Modifier.padding(
            start = 8.dp,
            top = if (isAtTop) 0.dp else 8.dp,
            end = 8.dp,
            bottom = 24.dp,
        ),
    ) {
        Box(
            modifier =
                if (isAtTop) Modifier.heightIn(min = BarHeight).padding(end = actionsWidth)
                else Modifier,
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.displaySmallEmphasized.dividingLongWords(title),
            )
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

private const val Title = "title"
private val BarHeight = 64.dp

private fun LazyListState.isMoved(): Boolean =
    firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0

/** Whether the bar at the top covers the large title. */
private fun LazyListState.isTitleGone(): Boolean {
    if (firstVisibleItemIndex > 0) return true
    val title = layoutInfo.visibleItemsInfo.firstOrNull { it.key == Title } ?: return false
    return title.offset + title.size / 2 < 0
}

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
