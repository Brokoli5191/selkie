package app.brokoli5191.selkie.ui.home

import app.brokoli5191.selkie.download.BreakStatus
import app.brokoli5191.selkie.download.Task
import app.brokoli5191.selkie.download.TaskState
import app.brokoli5191.selkie.download.breakStatuses
import app.brokoli5191.selkie.download.turns
import app.brokoli5191.selkie.errors.Remedy
import app.brokoli5191.selkie.history.HistoryEntry
import app.brokoli5191.selkie.media.MediaType
import java.util.TimeZone
import kotlin.time.Duration.Companion.days

/** One download on Home. */
sealed interface HomeItem {
    /** Stays the same when a download goes from the queue into the history. */
    val key: String
    /** Empty if nobody can tell yet. */
    val types: Set<MediaType>

    /** Something in the queue, or something that is done and shall not be in the history. */
    data class InQueue(val task: Task) : HomeItem {
        override val key: String
            get() = task.id

        override val types: Set<MediaType>
            get() = task.types
    }

    data class InHistory(val entry: HistoryEntry) : HomeItem {
        override val key: String
            get() = entry.taskId ?: "entry ${entry.id}"

        override val types: Set<MediaType>
            get() = entry.types
    }
}

/** Where they were when the download was done. */
internal val HomeItem.files: List<String>
    get() =
        when (this) {
            is HomeItem.InQueue -> (task.state as? TaskState.Completed)?.files.orEmpty()
            is HomeItem.InHistory -> entry.files.map { it.path }
        }

/**
 * Downloads that are in the same situation, and what stands above them.
 *
 * @param breaks of the websites that some of them wait for
 */
data class HomeSection(
    val kind: Kind,
    val items: List<HomeItem>,
    val breaks: List<BreakStatus> = emptyList(),
) {
    sealed interface Kind {
        data object Running : Kind

        data object Waiting : Kind

        /** The phone is full. Whoever makes room helps all of them at once. */
        data object WaitingForSpace : Kind

        /** Failed or canceled. It goes on when somebody wants it to. */
        data object Stopped : Kind

        /** @param day counts from the first of January 1970, null if nobody knows */
        data class Done(val day: Long?) : Kind
    }
}

private val HomeSection.tasks: List<Task>
    get() = items.filterIsInstance<HomeItem.InQueue>().map(HomeItem.InQueue::task)

/**
 * What goes on as soon as somebody wants it to. Everything else needs some other help before. A
 * proxy is out for all of them, and it may be back.
 */
val HomeSection.resumable: List<Task>
    get() = tasks.filter {
        it.state is TaskState.Canceled ||
            it.remedy == Remedy.Retry ||
            it.remedy == Remedy.ChangeProxy
    }

/**
 * What can leave the list together. A live stream that is not saved yet only goes by itself,
 * because nobody can get it a second time.
 */
val HomeSection.removable: List<Task>
    get() = tasks.filter { it.state.isStopped && !it.hasUnsavedRecording }

/** Whether there is one that stays when all the others leave. */
val HomeSection.keepsRecordings: Boolean
    get() = tasks.any { it.state.isStopped && it.hasUnsavedRecording }

/** What the user wants to see. Null stands for everything. */
data class HomeFilter(val state: StateFilter? = null, val type: MediaType? = null) {
    enum class StateFilter {
        Active,
        Stopped,
        Done,
    }

    fun toggled(state: StateFilter) = copy(state = state.takeIf { it != this.state })

    fun toggled(type: MediaType) = copy(type = type.takeIf { it != this.type })
}

/** How many finished downloads the start page shows. The rest is one tap away. */
const val LATEST_DOWNLOADS = 40

/**
 * Puts the queue and the latest downloads into one list. What is running comes first, then what
 * waits in the order of its turn, then what has stopped and at last what is done.
 *
 * @param history not more than [LATEST_DOWNLOADS]
 */
fun homeSections(
    tasks: List<Task>,
    history: List<HistoryEntry>,
    filter: HomeFilter = HomeFilter(),
    timeZone: TimeZone = TimeZone.getDefault(),
    now: Long = System.currentTimeMillis(),
): List<HomeSection> {
    val remembered = history.mapNotNullTo(mutableSetOf(), HistoryEntry::taskId)
    // What was done before that is only further down in the history. If the clock of the phone was
    // ahead for a while, everything that is done now comes before that.
    val since = history.getOrNull(LATEST_DOWNLOADS - 1)?.finishedAt?.takeIf { it <= now } ?: 0
    val unfinished = tasks.filterNot { it.state is TaskState.Completed }
    val unfinishedIds = unfinished.mapTo(mutableSetOf(), Task::id)
    val done = buildList {
        // The entry is written a moment before the task is done.
        history
            .filter { it.taskId !in unfinishedIds }
            .mapTo(this) {
                it.finishedAt to HomeItem.InHistory(it)
            }
        for (task in tasks) {
            if (task.state !is TaskState.Completed || task.id in remembered) continue
            val time = task.finishedAt ?: task.queuedAt
            if (time >= since || !task.isRemembered) add(time to HomeItem.InQueue(task))
        }
    }
    val sections = buildList {
        val (running, waiting) =
            unfinished
                .filter { it.state.isActive }
                .partition { it.state.isRunning && !it.waitsForUpdate }
        val (withoutSpace, next) =
            waiting.sortedBy(Task::queuedAt).partition { it.state is TaskState.WaitingForSpace }
        add(HomeSection.Kind.Running to running.toItems())
        add(HomeSection.Kind.Waiting to next.sortedWith(turns).toItems())
        add(HomeSection.Kind.WaitingForSpace to withoutSpace.toItems())
        add(
            HomeSection.Kind.Stopped to
                unfinished
                    .filter { it.state.isStopped }
                    .sortedByDescending(Task::queuedAt)
                    .toItems(),
        )
        done
            .sortedByDescending { (time, _) -> time ?: 0 }
            .groupBy({ (time, _) -> time?.toDay(timeZone) }, { (_, item) -> item })
            .forEach { (day, items) -> add(HomeSection.Kind.Done(day) to items) }
    }
    val breaks = tasks.breakStatuses()
    return sections
        .filter { (kind, _) -> filter.state == null || filter.state == kind.filter }
        .map { (kind, items) ->
            val shown = items.filter { filter.type == null || filter.type in it.types }
            HomeSection(kind, shown, breaks.filter { shown.any(it::holdsBack) })
        }
        .filter { it.items.isNotEmpty() }
}

private fun List<Task>.toItems() = map(HomeItem::InQueue)

private fun BreakStatus.holdsBack(item: HomeItem): Boolean =
    item is HomeItem.InQueue &&
        item.task.state == TaskState.Queued &&
        item.task.websiteBreak == websiteBreak

private val Task.waitsForUpdate: Boolean
    get() = (state as? TaskState.Updating)?.isWaiting == true

private val HomeSection.Kind.filter: HomeFilter.StateFilter
    get() =
        when (this) {
            HomeSection.Kind.Running,
            HomeSection.Kind.Waiting,
            HomeSection.Kind.WaitingForSpace -> HomeFilter.StateFilter.Active

            HomeSection.Kind.Stopped -> HomeFilter.StateFilter.Stopped
            is HomeSection.Kind.Done -> HomeFilter.StateFilter.Done
        }

/** Whether it is in the history as soon as it is done. */
private val Task.isRemembered: Boolean
    get() = preferences?.incognito == false

/** Counts the days since the first of January 1970, each of them from midnight to midnight. */
fun Long.toDay(timeZone: TimeZone = TimeZone.getDefault()): Long =
    Math.floorDiv(this + timeZone.getOffset(this), 1.days.inWholeMilliseconds)
