package app.brokoli5191.selkie.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestinationBuilder
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavOptions
import androidx.navigation.Navigator as LibraryNavigator
import androidx.navigation.compose.LocalOwnersProvider
import androidx.navigation.createGraph
import androidx.navigation.get
import androidx.navigation.toRoute
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.StateFlow

/** Each page has a navigator of its own. */
typealias Navigators = (NavBackStackEntry) -> Navigator

/** Shows the current page of the [controller], and what lies below it while that can be seen. */
@Composable
internal fun Pages(
    controller: NavHostController,
    start: Route,
    pages: NavGraphBuilder.() -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current
    val viewModels = checkNotNull(LocalViewModelStoreOwner.current).viewModelStore
    val stack =
        remember(controller) {
            PageStack().also {
                // Without them, the controller cannot take the pages from before a restart.
                controller.setViewModelStore(viewModels)
                controller.navigatorProvider.addNavigator(it)
                controller.graph = controller.createGraph(start, builder = pages)
                it.showRestored()
            }
        }
    val entries by stack.entries.collectAsState()
    val saved = rememberSaveableStateHolder()
    PagePile(
        state = stack.pile,
        canGoBack = entries.size > 1,
        onBack = controller::popBackStack,
        onPull = stack::prepare,
        onRest = stack::settle,
    ) { entry ->
        entry.LocalOwnersProvider(saved) {
            (entry.destination as PageStack.Page).content(entry)
        }
    }
    DisposableEffect(controller, lifecycle) {
        controller.setLifecycleOwner(lifecycle)
        onDispose(stack::settle)
    }
}

/** Adds the page for a route, which is the receiver of the [content]. */
internal inline fun <reified T : Route> NavGraphBuilder.page(
    noinline navigators: Navigators,
    noinline content: @Composable T.(Navigator) -> Unit,
) {
    addPage(T::class) { page ->
        val route = remember(page) { page.toRoute<T>() }
        route.content(remember(page) { navigators(page) })
    }
}

@PublishedApi
internal fun NavGraphBuilder.addPage(
    route: KClass<out Route>,
    content: @Composable (NavBackStackEntry) -> Unit,
) = destination(PageBuilder(provider[PageStack::class], route, content))

private class PageBuilder(
    navigator: PageStack,
    route: KClass<*>,
    private val content: @Composable (NavBackStackEntry) -> Unit,
) : NavDestinationBuilder<PageStack.Page>(navigator, route, emptyMap()) {
    override fun instantiateDestination() = PageStack.Page(navigator as PageStack, content)
}

/**
 * The part of the navigation library that knows how pages are shown. Its own host lets every
 * animation run on at a fixed pace as soon as the finger lets go, here a spring takes over.
 */
@LibraryNavigator.Name("page")
private class PageStack : LibraryNavigator<PageStack.Page>() {
    val pile = PagePileState<NavBackStackEntry> { it.id }

    val entries: StateFlow<List<NavBackStackEntry>>
        get() = state.backStack

    override fun createDestination() = Page(this) {}

    override fun navigate(
        entries: List<NavBackStackEntry>,
        navOptions: NavOptions?,
        navigatorExtras: Extras?,
    ) {
        val isFirst = state.backStack.value.isEmpty()
        entries.forEach(state::pushWithTransition)
        pile.show(state.backStack.value, isStill = isFirst)
    }

    override fun popBackStack(popUpTo: NavBackStackEntry, savedState: Boolean) {
        state.popWithTransition(popUpTo, savedState)
        pile.show(state.backStack.value)
    }

    /** What was open when Android ended the app does not come through [navigate]. */
    fun showRestored() = pile.show(state.backStack.value, isStill = true)

    /** The page below the one at the top can soon be seen, so it has to be ready. */
    fun prepare() = state.backStack.value.takeLast(2).forEach(state::prepareForTransition)

    /** Nothing moves any more: one page can be used, and those that have left are done. */
    fun settle() = state.transitionsInProgress.value.forEach(state::markTransitionComplete)

    class Page(
        navigator: PageStack,
        val content: @Composable (NavBackStackEntry) -> Unit,
    ) : NavDestination(navigator)
}
