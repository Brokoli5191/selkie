package app.brokoli5191.selkie.ui.home

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.BreakStatus
import app.brokoli5191.selkie.download.Progress
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.EmptyState
import app.brokoli5191.selkie.ui.component.FilterChips
import app.brokoli5191.selkie.ui.component.FilterToggle
import app.brokoli5191.selkie.ui.component.Heading
import app.brokoli5191.selkie.ui.component.IconAction
import app.brokoli5191.selkie.ui.component.MainButton
import app.brokoli5191.selkie.ui.component.Notice
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.animatedItem
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.isLow
import app.brokoli5191.selkie.ui.home.HomeSection.Kind
import app.brokoli5191.selkie.ui.scene.Picture
import app.brokoli5191.selkie.ui.text.dateText
import app.brokoli5191.selkie.ui.text.label
import app.brokoli5191.selkie.ui.text.message
import app.brokoli5191.selkie.ui.text.title
import app.brokoli5191.selkie.ui.theme.RowGap
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.card
import app.brokoli5191.selkie.ui.update.AppStatus
import app.brokoli5191.selkie.ui.update.AppUpdateActions
import app.brokoli5191.selkie.ui.update.AppUpdateState
import app.brokoli5191.selkie.ui.update.UpdateCard
import java.util.Calendar
import java.util.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

interface HomeActions : DownloadActions, AppUpdateActions {
    fun addLink()

    fun toggle(state: HomeFilter.StateFilter)

    fun toggle(type: MediaType)

    fun resumeAll(tasks: List<Task>)

    /** Asks before it does something. */
    fun removeAll()

    /** Shows what takes up the space on the phone. */
    fun freeSpace()

    fun openHistory()

    fun openSettings()

    /** Shows what is new in the next version of Selkie. */
    fun openUpdate()
}

/**
 * The queue and what was downloaded lately.
 *
 * @param state null as long as nobody knows what there is
 * @param progressOf is asked again and again, but only for what is running
 * @param canInstall whether Android lets Selkie install a new version of itself
 */
@Composable
fun HomeScreen(
    state: HomeState?,
    progressOf: (taskId: String) -> Progress?,
    app: AppUpdateState,
    canInstall: Boolean,
    actions: HomeActions,
    snackbars: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    var openSections by rememberSaveable { mutableStateOf(emptySet<String>()) }
    Screen(
        title = stringResource(R.string.selkie),
        modifier = modifier,
        actions = {
            IconAction(
                R.drawable.ic_history,
                stringResource(R.string.all_downloads),
                actions::openHistory,
            )
            IconAction(
                R.drawable.ic_settings,
                stringResource(R.string.settings),
                actions::openSettings,
            )
        },
        mainAction = {
            MainButton(
                text = stringResource(R.string.add_link),
                onClick = actions::addLink,
                icon = R.drawable.ic_add,
            )
        },
        snackbars = snackbars,
    ) {
        if (state == null) return@Screen
        fun update() {
            val offer = app.status as? AppStatus.Outdated ?: return
            item(key = "update") {
                UpdateCard(
                    app = app,
                    offer = offer,
                    canInstall = canInstall,
                    actions = actions,
                    modifier = animatedItem().padding(bottom = 20.dp),
                    onNews = actions::openUpdate,
                )
            }
        }
        if (state.isEmpty) {
            update()
            item(key = "empty") {
                EmptyState(Picture.Home, stringResource(R.string.home_empty), animatedItem())
            }
            return@Screen
        }
        if (state.hasFilters) {
            item(key = "filters") {
                Filters(state.filter, actions, animatedItem().padding(bottom = 20.dp))
            }
        }
        fun downloads(rows: List<HomeRow>) =
            items(count = rows.size, key = { rows[it].key }) { index ->
                when (val row = rows[index]) {
                    is HomeRow.Head -> Head(row.section, actions)
                    is HomeRow.Break -> Break(row.status, actions)
                    is HomeRow.More -> More(row) { openSections += row.kind.toString() }
                    is HomeRow.Item ->
                        Download(
                            row = row,
                            isFileGone = row.key in state.withoutFiles,
                            progress = { progressOf(row.key) },
                            actions = actions,
                        )
                }
            }
        // Whoever opens Selkie during a download wants to see that and not a new version.
        val (running, others) =
            state.sections
                .toRows { state.filter.state != null || it.toString() in openSections }
                .partition { it is HomeRow.Item && it.kind == Kind.Running }
        downloads(running)
        update()
        if (state.sections.isEmpty()) {
            item(key = "nothing") {
                EmptyState(
                    R.drawable.ic_search,
                    stringResource(R.string.nothing_matches),
                    animatedItem(),
                )
            }
        }
        downloads(others)
        if (state.filter.state != HomeFilter.StateFilter.Active) {
            group {
                row(key = "all downloads") {
                    ActionRow(
                        title = stringResource(R.string.all_downloads),
                        onClick = actions::openHistory,
                        icon = R.drawable.ic_history,
                    )
                }
            }
        }
    }
}

@Composable
private fun Filters(filter: HomeFilter, actions: HomeActions, modifier: Modifier) {
    FilterChips(modifier) {
        HomeFilter.StateFilter.entries.forEach {
            val text =
                when (it) {
                    HomeFilter.StateFilter.Active -> R.string.filter_active
                    HomeFilter.StateFilter.Stopped -> R.string.filter_stopped
                    HomeFilter.StateFilter.Done -> R.string.filter_done
                }
            FilterToggle(stringResource(text), it == filter.state, { actions.toggle(it) })
        }
        MediaType.entries.forEach {
            FilterToggle(stringResource(it.label), it == filter.type, { actions.toggle(it) })
        }
    }
}

/**
 * Something in the list. All sections are one list, because a download can only move from one to
 * the next if it stays the same item.
 */
private sealed interface HomeRow {
    val key: String

    data class Head(val section: HomeSection) : HomeRow {
        override val key = "head ${section.kind}"
    }

    /** Says once for all of them why they wait. */
    data class Break(val status: BreakStatus) : HomeRow {
        override val key = "break ${status.websiteBreak.website}"
    }

    data class Item(val item: HomeItem, val kind: Kind, val index: Int, val count: Int) : HomeRow {
        override val key = item.key
    }

    /** Stands for those at the end of a long section. */
    data class More(val kind: Kind, val hidden: Int, val index: Int) : HomeRow {
        override val key = "more $kind"
    }
}

/** How many downloads are in view as long as nobody wants to see all of them. */
private val Kind.inView: Int
    get() =
        when (this) {
            Kind.Waiting,
            Kind.WaitingForSpace,
            Kind.Stopped -> 4

            Kind.Running,
            is Kind.Done -> Int.MAX_VALUE
        }

/** @param isOpen whether all downloads in a section are in view, however many there are */
private fun List<HomeSection>.toRows(isOpen: (Kind) -> Boolean): List<HomeRow> =
    flatMap { section ->
        val (kind, items) = section
        val shown = if (isOpen(kind)) items else items.take(kind.inView)
        val hidden = items.size - shown.size
        val count = shown.size + if (hidden > 0) 1 else 0
        buildList {
            if (kind != Kind.Running) add(HomeRow.Head(section))
            section.breaks.mapTo(this, HomeRow::Break)
            shown.forEachIndexed { index, item -> add(HomeRow.Item(item, kind, index, count)) }
            if (hidden > 0) add(HomeRow.More(kind, hidden, index = shown.size))
        }
    }

@Composable
private fun LazyItemScope.Head(section: HomeSection, actions: HomeActions) {
    val title = section.kind.title
    val resumable = section.resumable
    val removable = section.removable
    when {
        section.kind == Kind.WaitingForSpace ->
            Heading(
                text = title,
                action = stringResource(R.string.free_up_space),
                onAction = actions::freeSpace,
                modifier = animatedItem(),
            )

        // A single download has buttons of its own.
        resumable.size > 1 || removable.size > 1 ->
            Heading(
                text = title,
                action = stringResource(R.string.resume_all).takeIf { resumable.size > 1 },
                onAction = { actions.resumeAll(resumable) },
                modifier = animatedItem(),
            ) {
                if (removable.size > 1) {
                    IconAction(
                        icon = R.drawable.ic_delete,
                        label = stringResource(R.string.remove_all),
                        onClick = actions::removeAll,
                    )
                }
            }

        else -> Heading(title, animatedItem())
    }
}

@Composable
private fun LazyItemScope.Break(status: BreakStatus, actions: HomeActions) {
    val isResting = status.stage == BreakStatus.Stage.Resting
    Notice(
        text = status.message(),
        icon = R.drawable.ic_coffee,
        modifier = animatedItem().padding(bottom = 12.dp),
        title = status.title(),
        quietAction = stringResource(R.string.try_now).takeIf { isResting },
        onQuietAction = { actions.tryNow(status.next) },
    )
}

@Composable
private fun LazyItemScope.Download(
    row: HomeRow.Item,
    isFileGone: Boolean,
    progress: () -> Progress?,
    actions: DownloadActions,
) {
    val isRunning = row.kind == Kind.Running
    val gap =
        when {
            row.index == row.count - 1 -> 20.dp
            isRunning -> 10.dp
            else -> RowGap
        }
    DownloadItem(
        item = row.item,
        form =
            when {
                !isRunning -> ItemForm.Row
                row.count == 1 && !isLow -> ItemForm.LargeCard
                else -> ItemForm.Card
            },
        corners =
            if (isRunning) SelkieShapes.Card else SelkieShapes.row(row.index, row.count).resting,
        isFileGone = isFileGone,
        progress = progress,
        actions = actions,
        modifier = animatedItem().padding(bottom = gap),
    )
}

@Composable
private fun LazyItemScope.More(row: HomeRow.More, onClick: () -> Unit) {
    val place =
        RowPlace(
            shapes = SelkieShapes.row(row.index, count = row.index + 1),
            color = MaterialTheme.colorScheme.card,
        )
    place.ActionRow(
        title =
            pluralStringResource(
                if (row.kind == Kind.Stopped) R.plurals.show_stopped else R.plurals.show_waiting,
                row.hidden,
                row.hidden,
            ),
        onClick = onClick,
        modifier = animatedItem().padding(bottom = 20.dp),
        icon = R.drawable.ic_keyboard_arrow_down,
    )
}

private val Kind.title: String
    @Composable
    get() =
        when (this) {
            Kind.Running -> stringResource(R.string.filter_active)
            Kind.Waiting -> stringResource(R.string.waiting_downloads)
            Kind.WaitingForSpace -> stringResource(R.string.state_waiting_for_space)
            Kind.Stopped -> stringResource(R.string.filter_stopped)
            is Kind.Done -> dayText(day)
        }

/** @param day see [toDay] */
@Composable
fun dayText(day: Long?, now: () -> Long = System::currentTimeMillis): String {
    // Whoever comes back the next morning may find the same window, or looks at it at midnight.
    var looks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        looks++
        onPauseOrDispose {}
    }
    LaunchedEffect(looks) {
        delay(untilMidnight(now()))
        looks++
    }
    val today = key(looks) { now().toDay() }
    return when (day) {
        null -> stringResource(R.string.earlier)
        today -> stringResource(R.string.today)
        today - 1 -> stringResource(R.string.yesterday)
        else -> {
            val noon = (day.days + 12.hours).inWholeMilliseconds
            // Everybody knows which year it is, as long as it is this one.
            val parts = if (yearOf(day) == yearOf(today)) "MMMMdEEEE" else "yMMMMdEEEE"
            dateText(noon - TimeZone.getDefault().getOffset(noon), parts)
        }
    }
}

private fun untilMidnight(now: Long): Duration {
    val midnight =
        Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
            listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND)
                .forEach { set(it, 0) }
        }
    return (midnight.timeInMillis - now).milliseconds
}

private fun yearOf(day: Long): Int =
    Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        .apply { timeInMillis = day.days.inWholeMilliseconds }
        .get(Calendar.YEAR)
