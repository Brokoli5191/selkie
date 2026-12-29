package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.FreeSpace
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.StorageSpace
import app.brokoli5191.selkie.storage.files
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What there is already of a download that is not done, in bytes.
 *
 * @param unfinished is going to grow, or gets written once more
 * @param finished only has to be saved. That goes for a live stream as well: if there is no room to
 *   write it once more, it stays as it is.
 */
data class Kept(val unfinished: Long = 0, val finished: Long = 0) {
    val all: Long
        get() = unfinished + finished
}

/**
 * The room that all downloads in the queue have together.
 *
 * @param kept by the ID of the task
 */
data class Space(val free: FreeSpace, val kept: Map<String, Kept> = emptyMap()) {
    fun keptOf(task: Task): Kept = kept[task.id] ?: Kept()
}

/** Whether at least one of them waits because the phone or its SD card is full. */
val List<Task>.needSpace: Boolean
    get() = any { it.state is TaskState.WaitingForSpace }

/** With so much on the phone, at least one of those that wait can go on. In bytes. */
internal fun List<Task>.leastSpaceToGoOn(): Long =
    mapNotNull { it.state as? TaskState.WaitingForSpace }
        .filterNot { it.isOnCard }
        .minOfOrNull { it.needed } ?: 0

fun interface SpaceMeter {
    /**
     * @param tasks those that share the space
     * @param wanted if less than that is free, Android is asked to make room
     */
    suspend fun measure(tasks: List<Task>, wanted: Long): Space
}

class DeviceSpaceMeter(private val space: StorageSpace, private val library: MediaLibrary) :
    SpaceMeter {
    override suspend fun measure(tasks: List<Task>, wanted: Long): Space =
        Space(
            free = space.usable(wanted),
            kept = withContext(Dispatchers.IO) { tasks.associate { it.id to keptOf(it) } },
        )

    private fun keptOf(task: Task): Kept {
        val staging = library.staging(task.id, task.preferences?.hiddenFolder == true)
        val unfinished = staging.parts.files().sumOf(File::length)
        return Kept(unfinished = unfinished, finished = staging.size - unfinished)
    }
}

/**
 * Who has to wait while there is little room, and who can go on again. Those that were added first
 * come first, but a song may pass a film that does not fit.
 *
 * As long as nobody has run out of space, everybody may try. What websites say about sizes is not
 * good enough to keep anybody from it.
 */
internal fun List<Task>.sharing(space: Space): List<Task> {
    if (!needSpace) return this
    val room = Room(space)
    filter { it.state.isRunning }.forEach(room::giveTo)
    val states = filter {
        it.state is TaskState.WaitingForSpace || it.state == TaskState.Queued
    }
    // Whoever waits for a website as well gets a share when that is over.
    .filterNot { it.state == TaskState.Queued && (it.beginsAnyway || it.isHeldBack) }
        .sortedBy(Task::queuedAt)
        .associate { it.id to (room.giveTo(it) ?: TaskState.Queued) }
    return map { task -> states[task.id]?.let { task.copy(state = it) } ?: task }
}

/** Somebody has told it to try, or there is a recording that only has to be saved. */
private val Task.beginsAnyway: Boolean
    get() = ignoresSpace || recording == Task.Recording.Stopped

/** What the downloads that come first leave for the others, in bytes. */
private class Room(private val space: Space) {
    /** On the phone, as long as they are at work. */
    private var now = space.free.phone

    /** On the phone, when they are done. */
    private var later = space.free.phone

    /** Null if nothing goes there. */
    private var onCard = space.free.card

    /**
     * Reserves what [task] needs. If there is not enough, it gets nothing, and this is what it has
     * to wait for.
     */
    fun giveTo(task: Task): TaskState.WaitingForSpace? =
        waitingFor(task).also { if (it == null) take(task) }

    private fun take(task: Task) {
        val need = task.spaceNeed?.atLeast ?: return
        val kept = space.keptOf(task)
        val demand = task.demand(need, kept)
        val card = onCard
        now -= demand.phone
        if (card != null && task.canGoToCard) onCard = card - demand.card
        else later -= (need.result - kept.all).coerceAtLeast(0)
    }

    private fun waitingFor(task: Task): TaskState.WaitingForSpace? {
        val need = task.spaceNeed
        val kept = space.keptOf(task)
        val known = task.state as? TaskState.WaitingForSpace
        val demand = task.demand(need, kept).orAsMuchAs(known)
        // Nobody has to stop because of a website that may have said too much. But who has run out
        // of space goes on when there is enough, and not a little earlier.
        val least = if (known != null) demand else task.demand(need?.atLeast, kept)
        val card = onCard
        val waiting =
            when {
                // If it is only the others who take the room, it does not help to delete anything.
                least.phone > now.coerceAtLeast(0) -> waiting(demand.phone, later)
                card != null && least.card > card -> waiting(demand.card, card, isOnCard = true)
                else -> null
            }
        return if (task.isClear(kept)) waiting else waiting?.copy(missing = null)
    }
}

/**
 * What a download waits for that has just run out of space. Null if there is enough by now: then it
 * is something else, and nobody can tell when that ends.
 */
internal fun Task.waitingAfterFullStorage(space: Space): TaskState.WaitingForSpace? {
    val kept = space.keptOf(this)
    val demand = demand(spaceNeed, kept)
    // It has not worked with what is free, so it takes a little more than that.
    fun nextTry(needed: Long, free: Long, more: Long, isOnCard: Boolean = false) =
        if (needed + more <= free) null else waiting(maxOf(needed, free) + more, free, isOnCard)

    val card = space.free.card?.takeIf { canGoToCard && isOnlyToSave(kept) }
    return card?.let { nextTry(demand.card, it, A_LITTLE, isOnCard = true) }
        ?: if (isClear(kept)) nextTry(demand.phone, space.free.phone, A_LITTLE)
        else nextTry(demand.phone, space.free.phone, usualSize)?.copy(missing = null)
}

private fun waiting(needed: Long, free: Long, isOnCard: Boolean = false) =
    TaskState.WaitingForSpace(
        needed = needed,
        missing = (needed - free).takeIf { it > 0 }?.roundedUp(),
        isOnCard = isOnCard,
    )

/** Nothing is missing but the way to its folder. */
private fun Task.isOnlyToSave(kept: Kept): Boolean =
    kept.finished > 0 && kept.unfinished == 0L && !isRecording

/** Whether anybody can say how much is missing. */
private fun Task.isClear(kept: Kept): Boolean = spaceNeed != null || isOnlyToSave(kept)

/**
 * What a download still takes, in bytes.
 *
 * @param phone at the moment when that is the most
 * @param card when it is done
 */
private data class Demand(val phone: Long, val card: Long) {
    /** Who has run out of space once knows more than the website. */
    fun orAsMuchAs(known: TaskState.WaitingForSpace?): Demand =
        when {
            known == null -> this
            known.isOnCard -> copy(card = maxOf(card, known.needed))
            else -> copy(phone = maxOf(phone, known.needed))
        }
}

private fun Task.demand(need: SpaceNeed?, kept: Kept): Demand {
    val phone =
        when {
            isOnlyToSave(kept) -> 0L
            need == null -> maxOf(usualSize, kept.unfinished)
            else -> need.rest(kept)
        }
    val card =
        when {
            !canGoToCard -> 0L
            isOnlyToSave(kept) -> kept.finished
            else -> need?.result ?: 0L
        }
    return Demand(phone, card)
}

private fun SpaceNeed.rest(kept: Kept): Long {
    // If the website has said too little, the copy gets larger as well.
    val growth = (kept.unfinished.toDouble() / download).coerceAtLeast(1.0)
    return (download - kept.all).coerceAtLeast(0) + (copy * growth).toLong()
}

/** So much should be free for something if nobody knows how large it is. */
private val Task.usualSize: Long
    get() = if (MediaType.Video in types) 500_000_000 else 50_000_000

/** The number does not have to change each time when another app writes a line into its log. */
private fun Long.roundedUp(): Long = (this + STEP - 1) / STEP * STEP

private const val STEP = 10_000_000L

private const val A_LITTLE = 50_000_000L
