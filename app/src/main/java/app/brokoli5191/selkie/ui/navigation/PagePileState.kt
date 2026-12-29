package app.brokoli5191.selkie.ui.navigation

import android.os.SystemClock
import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * What lies on a [PagePile]. It can change its mind at any time: a page then turns around where it
 * is, with the speed that it has.
 *
 * @param key pages with the same key are the same one with other content. It has to have the same
 *   hash code after a restart.
 */
@Stable
internal class PagePileState<T : Any>(private val key: (T) -> Any) {
    /** From the bottom to the top, also those that are on their way out. */
    private val pages = mutableStateListOf<PileItem<T>>()

    /** What belongs on the pile. */
    private var wanted by mutableStateOf(emptyList<T>())

    /** Counts what has happened to the pile. */
    var changes by mutableIntStateOf(0)
        private set

    /** The pages that somebody can see. One that lies still hides everything below it. */
    val visible: List<PileItem<T>>
        get() = pages.drop(pages.indexOfLast { it.isAtRest }.coerceAtLeast(0))

    /** The one that somebody uses. */
    val top: PileItem<T>?
        get() = pages.lastOrNull { !it.isLeaving }

    val isAtRest: Boolean
        get() = pages.all { it.isAtRest }

    /**
     * A page that is new at the top slides over the others. If there is none, the pages that are
     * not among these any more slide away.
     *
     * @param wanted from the bottom to the top
     * @param isStill whether everything is at its place at once
     */
    fun show(wanted: List<T>, isStill: Boolean = false) {
        if (wanted == this.wanted) return
        this.wanted = wanted
        val keys = wanted.map(key)
        val isCovered = keys.isNotEmpty() && pages.none { it.key == keys.last() }
        // Nobody has to watch how a page leaves that lies below another one.
        pages.removeAll { it.key !in keys && !it.isShown }
        if (!isCovered) pages.forEach { if (it.key !in keys) it.leave() }
        wanted.forEachIndexed { index, content ->
            val known = pages.find { it.key == keys[index] }
            if (known != null) {
                known.content = content
                known.stay()
            } else {
                val slidesIn = !isStill && index == wanted.lastIndex
                pages += PileItem(content, keys[index], way = if (slidesIn) 1f else 0f)
            }
        }
        changes++
    }

    /** Moves an [item] as long as it is on the screen. */
    suspend fun keepMoving(item: PileItem<T>, spec: () -> FiniteAnimationSpec<Float>) =
        coroutineScope {
            // Each one ends the one before it, but only after it has learned how fast that was.
            for (turn in item.turns) launch {
                item.move(spec())
                tidyUp(item)
            }
        }

    /** An [item] has arrived where it had to go. */
    private fun tidyUp(item: PileItem<T>) {
        if (item.isLeaving) pages -= item
        val keys = wanted.map(key)
        pages.removeAll { it.key !in keys && it !in visible }
    }

    /** How much of an [item] is hidden, from 0 to 1. */
    fun coverOf(item: PileItem<T>): Float {
        val place = pages.indexOf(item)
        // One that has just left is still drawn once more.
        if (place < 0) return 0f
        return (place + 1..pages.lastIndex).maxOfOrNull { 1f - pages[it].way } ?: 0f
    }

    /**
     * The page at the top follows a finger.
     *
     * @param events where the finger is. There are none if somebody has pressed a button.
     * @param canMove false if the page waits until the finger lets go
     * @param onPull called when the finger begins to move the page
     * @param onBack called when the finger has let go and wants the page to leave
     */
    suspend fun pull(
        events: Flow<BackEventCompat>,
        canMove: Boolean,
        onPull: () -> Unit,
        onBack: () -> Unit,
    ) {
        val page = top
        val finger = FingerSpeed()
        try {
            events.collect {
                if (page == null || !canMove) return@collect
                if (!page.isHeld) {
                    page.hold()
                    changes++
                    onPull()
                }
                page.follow(it.progress)
                finger.moveTo(it.progress)
            }
            if (page?.isHeld == true) page.speed = finger.current()
            onBack()
            // An answer that comes through a flow takes until the next frame.
            repeat(2) { if (page?.isLeaving == false) withFrameNanos {} }
        } finally {
            page?.letGo()
        }
    }
}

/** A page on a pile. */
@Stable
internal class PileItem<T>(content: T, val key: Any, way: Float) {
    var content by mutableStateOf(content)

    private val animation = Animatable(way, visibilityThreshold = 0.0005f)

    /** 0 at its place and 1 beside the window. */
    val way: Float
        get() = animation.value.coerceIn(0f, 1f)

    /** How many windows it moves in a second. */
    var speed = 0f

    var isLeaving by mutableStateOf(false)
        private set

    var isHeld by mutableStateOf(false)
        private set

    /** Whether it lies where it belongs and hides what is below it. */
    var isAtRest by mutableStateOf(way == 0f)
        private set

    /** Something comes in here whenever it has another way to go. */
    val turns = Channel<Unit>(Channel.CONFLATED).apply { trySend(Unit) }

    /** Whether it is on the screen, also if only its edge can be seen. */
    var isShown = false

    /** @param way where the finger is that holds it */
    suspend fun follow(way: Float) = animation.snapTo(way)

    fun hold() {
        isHeld = true
        isAtRest = false
        speed = 0f
    }

    fun letGo() {
        isHeld = false
        turns.trySend(Unit)
    }

    fun leave() {
        if (isLeaving) return
        isLeaving = true
        isAtRest = false
        turns.trySend(Unit)
    }

    fun stay() {
        if (!isLeaving) return
        isLeaving = false
        turns.trySend(Unit)
    }

    /** Goes to its place or out of the window, unless a finger holds it. */
    suspend fun move(spec: FiniteAnimationSpec<Float>) {
        if (isAtRest || isHeld && !isLeaving) return
        animation.animateTo(if (isLeaving) 1f else 0f, spec, initialVelocity = speed) {
            speed = velocity
        }
        speed = 0f
        isAtRest = !isLeaving
    }
}

/** What a page takes along when the finger lets go of it. */
private class FingerSpeed {
    private val tracker = VelocityTracker1D(isDataDifferential = false)
    private var time = 0L

    fun moveTo(place: Float) {
        time = SystemClock.uptimeMillis()
        tracker.addDataPoint(time, place)
    }

    fun current(): Float {
        // Nothing comes from a finger that has stopped.
        val hasStopped = SystemClock.uptimeMillis() - time > 50
        val speed = if (hasStopped) 0f else tracker.calculateVelocity()
        return if (speed.isFinite()) speed.coerceIn(-MAX_SPEED, MAX_SPEED) else 0f
    }

    private companion object {
        const val MAX_SPEED = 6f
    }
}
