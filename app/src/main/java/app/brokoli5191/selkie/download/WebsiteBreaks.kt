package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.links.websiteBehind
import app.brokoli5191.selkie.net.NetworkState
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.serialization.Serializable

/**
 * A website has asked for fewer requests. Until the break is over, nothing new begins there. Then
 * one download goes first, and the others follow as soon as that one gets through.
 *
 * All tasks that need the website carry the same break. So it is still there when the app comes
 * back, and it is gone when nobody needs the website any more.
 */
@Serializable
data class WebsiteBreak(
    val website: String,
    /** By the clock of the phone. Always a full minute, because the app says when that is. */
    val until: Long,
    /** Each break is longer than the one before, as long as nothing has come of the attempts. */
    val number: Int = 1,
    /** Where the website has asked for it, see [NetworkState.id]. Another one can get through. */
    val network: Long = 0,
    /**
     * Something comes from the website again, and nobody waits any more. The break is remembered
     * until a download is done, because some websites only let the beginning through.
     */
    val isOver: Boolean = false,
)

/** YouTube turns people away for up to an hour. */
private val LENGTHS = listOf(1.minutes, 5.minutes, 15.minutes, 30.minutes, 60.minutes)

/** So long after a break, being turned away has nothing to do with it any more. */
private val FORGOTTEN = 1.hours.inWholeMilliseconds

private val MINUTE = 1.minutes.inWholeMilliseconds

private fun endOfBreak(number: Int, now: Long): Long {
    val length = LENGTHS[(number - 1).coerceIn(LENGTHS.indices)].inWholeMilliseconds
    return (now + length + MINUTE - 1) / MINUTE * MINUTE
}

/**
 * Whose turn it is. Whoever goes first and is turned away lets another one go first the next time.
 * Otherwise a single video that a website never hands out would stop all the others.
 */
internal val turns: Comparator<Task> =
    compareBy(Task::isHeldBack, { !it.isTrying }, Task::refusals, Task::queuedAt)

private val Task.isLive: Boolean
    get() = info.isLive || recording != null

/** All websites that it needs. Only a command can have several links. */
private val Task.websites: Set<String>
    get() {
        val links = if (job is Task.Job.Command) url.lines() else listOf(pageUrl)
        return links.mapNotNullTo(mutableSetOf(), ::websiteBehind)
    }

/**
 * The website that needs a break if it turns this task away. Null if the task has to wait on its
 * own: a live stream does not wait for anybody, and if a command needs several websites, nobody
 * knows which one it was.
 */
internal val Task.websiteToSpare: String?
    get() = if (isLive) null else websites.singleOrNull()

private fun Task.breakOf(website: String): WebsiteBreak? = websiteBreak?.takeIf {
    it.website == website
}

private fun Task.withoutBreak(): Task = copy(websiteBreak = null, isTrying = false)

/** Forgets everything that has happened with the website before. */
internal fun Task.withNewChances(): Task = withoutBreak().copy(refusals = 0)

/**
 * A website has turned a task away. The task goes back into the queue, and everything else that
 * needs the website waits with it.
 *
 * @param website see [websiteToSpare]
 * @param error what the task says if nothing helps in the end
 * @param network the ID of the network in which it has happened
 */
internal fun List<Task>.afterRefusal(
    id: String,
    website: String,
    error: TaskError,
    now: Long,
    network: Long,
): List<Task> {
    if (none { it.id == id && it.state.isRunning }) return this
    val last = firstNotNullOfOrNull { it.breakOf(website) }
    // Something had begun before the break, or somebody did not want to wait. The website does not
    // need any longer because of that.
    val isEarly = last != null && now < last.until
    val number =
        when {
            last == null || now - last.until > FORGOTTEN -> 1
            isEarly -> last.number
            else -> last.number + 1
        }
    // As long as something still comes from there, waiting is worth it.
    val isHopeless =
        number > LENGTHS.size &&
            none { it.id != id && it.state.usesYtDlp && website in it.websites }
    if (isHopeless) return givingUp(id, website, error)

    val next =
        if (isEarly) last.copy(network = network, isOver = false)
        else WebsiteBreak(website, endOfBreak(number, now), number, network)
    val hasGoneFirst = last != null && number > last.number
    return map {
        when {
            it.id == id ->
                it.copy(
                    state = TaskState.Queued,
                    websiteBreak = next,
                    isTrying = false,
                    refusals = it.refusals + if (hasGoneFirst) 1 else 0,
                )

            it.breakOf(website) != null -> it.copy(websiteBreak = next)
            else -> it
        }
    }
}

/**
 * Nothing has come from the website for about two hours. Now somebody else has to decide when it is
 * worth another try. Only one task has failed, nothing is wrong with those that waited for it.
 */
private fun List<Task>.givingUp(id: String, website: String, error: TaskError) = map {
    when {
        it.id == id -> it.withoutBreak().copy(state = TaskState.Failed(error))
        it.breakOf(website) == null -> it
        it.state == TaskState.Queued ->
            it.withoutBreak().copy(state = TaskState.Canceled(isInterrupted = true))

        else -> it.withoutBreak()
    }
}

/** If a task has gone first and something comes from the website, the others follow. */
internal fun List<Task>.afterGettingThrough(id: String): List<Task> {
    val rest = firstOrNull { it.id == id && it.isTrying }?.websiteBreak ?: return this
    return map {
        if (it.breakOf(rest.website) == null) it
        else it.copy(websiteBreak = rest.copy(isOver = true), isTrying = false)
    }
}

/**
 * Passes every break on to all that need the website, also to those that have come later. When the
 * time is over, or if the phone is in another network by now, one of them may go first.
 */
internal fun List<Task>.withBreaks(now: Long, network: NetworkState): List<Task> {
    val known = mapNotNull(Task::websiteBreak).associateBy(WebsiteBreak::website)
    if (known.isEmpty()) return this
    val breaks =
        known.values
            .filterNot { rest -> any { it.isProofAgainst(rest) } }
            // If somebody sets back the clock, nobody has to wait for longer because of that.
            .map { it.copy(until = minOf(it.until, endOfBreak(it.number, now))) }
    val tasks = map { it.withOneOf(breaks) }
    val first =
        breaks
            .filter { rest ->
                val isElsewhere = network.isConnected && network.id != rest.network
                !rest.isOver && (now >= rest.until || isElsewhere)
            }
            .mapNotNull { tasks.firstToTry(it.website)?.id }
    return tasks.map { if (it.id in first) it.copy(isTrying = true) else it }
}

/** What was running before the break says nothing about what the website does now. */
private fun Task.isProofAgainst(rest: WebsiteBreak): Boolean =
    state is TaskState.Completed && breakOf(rest.website) != null && (isTrying || rest.isOver)

/** If somebody needs several websites, the break counts that takes the longest. */
private fun Task.withOneOf(breaks: List<WebsiteBreak>): Task {
    if (!state.isActive || isLive) return withoutBreak()
    val needed = websites
    val rest =
        breaks
            .filter { it.website in needed }
            .maxWithOrNull(compareBy({ !it.isOver }, WebsiteBreak::until)) ?: return withoutBreak()
    // Whoever has to wait for something else, for example for a network, lets another one go first.
    val canTry = !rest.isOver && (state == TaskState.Queued || state.usesYtDlp)
    val isStillTrying = isTrying && canTry && breakOf(rest.website) != null
    return copy(websiteBreak = rest, isTrying = isStillTrying)
}

/** Null if one of them is at it already. */
private fun List<Task>.firstToTry(website: String): Task? {
    val waiting = filter { it.breakOf(website) != null }
    return if (waiting.any(Task::isTrying)) null
    else waiting.filter(Task::isHeldBack).minWithOrNull(turns)
}

/** When the next break is over that somebody waits for. Null if nobody waits for any. */
internal fun List<Task>.nextEndOfBreak(now: Long): Long? =
    filter(Task::isHeldBack).mapNotNull { it.websiteBreak?.until }.filter { it > now }.minOrNull()

/**
 * What there is to say about a break, once for all downloads that wait.
 *
 * @param next goes first if somebody does not want to wait any longer
 */
data class BreakStatus(val websiteBreak: WebsiteBreak, val stage: Stage, val next: Task) {
    enum class Stage {
        Resting,
        /** One of them wants to go first and only needs a free place for that. */
        WaitingForPlace,
        /** One of them is finding out whether it goes on. */
        Trying,
    }
}

/** For all breaks that somebody waits for, beginning with the one that is over first. */
fun List<Task>.breakStatuses(): List<BreakStatus> =
    mapNotNull(Task::websiteBreak)
        .filterNot(WebsiteBreak::isOver)
        .distinctBy(WebsiteBreak::website)
        .sortedBy(WebsiteBreak::until)
        .mapNotNull { rest ->
            val tasks = filter { it.breakOf(rest.website) != null }
            val waiting = tasks.filter { it.state == TaskState.Queued }
            val stage =
                when {
                    tasks.any { it.isTrying && it.state.isRunning } -> BreakStatus.Stage.Trying
                    waiting.any(Task::isTrying) -> BreakStatus.Stage.WaitingForPlace
                    else -> BreakStatus.Stage.Resting
                }
            waiting.minWithOrNull(turns)?.let { BreakStatus(rest, stage, it) }
        }
