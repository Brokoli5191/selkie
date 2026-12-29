package app.brokoli5191.selkie.settings

import android.util.Log
import app.brokoli5191.selkie.download.TaskError
import app.brokoli5191.selkie.download.ToolRepair
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.isAboutPython
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.update.LookingTime
import app.brokoli5191.selkie.update.UpdateProblem
import app.brokoli5191.selkie.update.lasting
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/**
 * Decides when a program is updated, following the settings.
 *
 * There is one update at a time. Whoever wants one in the meantime gets the result of that, and it
 * does not stop when nobody waits for it any more.
 *
 * @param installed the version in use, null if the program is not there
 * @param prepare returns when everything is there that came with the app
 * @param allowUnpacking lets everything be unpacked once more if Python does not start
 * @param installNewest puts the newest version in its place and returns whether that is another
 * @param isBusy whether somebody would have to wait because of an update
 */
class ToolUpdates(
    private val tool: Tool,
    private val scope: CoroutineScope,
    private val settings: Settings,
    private val installed: StateFlow<String?>,
    private val prepare: suspend () -> Unit = {},
    private val allowUnpacking: () -> Unit = {},
    private val installNewest: suspend () -> Boolean,
    private val isBusy: () -> Boolean,
    private val networks: Flow<NetworkState>,
    private val now: () -> Long = System::currentTimeMillis,
) : ToolRepair {
    /** Whether there is an update right now, or what became of the one that the user wanted. */
    sealed interface State {
        data object Idle : State

        data object Running : State

        data object UpToDate : State

        /** It was not there before. */
        data object Installed : State

        data object Updated : State

        data class Failed(val problem: UpdateProblem) : State
    }

    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()

    private val lock = Any()
    private var running: Deferred<Result<State>>? = null
    private var isResultWanted = false

    override suspend fun version(): String {
        try {
            prepare()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            // Whoever runs the program now gets the same problem and can say what it is.
            Log.w("ToolUpdates", "$tool is not ready", e)
        }
        return installed.value.orEmpty()
    }

    override fun allowUnpacking() = allowUnpacking.invoke()

    /** Updates because the user wants it. It goes on when the user leaves the screen. */
    fun start() {
        synchronized(lock) {
            if (state.value.isAboutPython) allowUnpacking()
            isResultWanted = true
            begin()
        }
    }

    /** Forgets what became of the last update, or what will become of the one that is running. */
    fun forgetResult() {
        synchronized(lock) {
            isResultWanted = false
            mutableState.update { if (it == State.Running) it else State.Idle }
        }
    }

    /** Updates now, or as soon as the program is not in use. */
    private fun begin(): Deferred<Result<State>> =
        synchronized(lock) {
            running
                ?: scope
                    .async(start = CoroutineStart.LAZY) { install().also(::finish) }
                    .also {
                        running = it
                        mutableState.value = State.Running
                        it.start()
                    }
        }

    private fun finish(result: Result<State>) =
        synchronized(lock) {
            running = null
            mutableState.value =
                if (isResultWanted) result.getOrElse { State.Failed(UpdateProblem.of(it)) }
                else State.Idle
            isResultWanted = false
        }

    private suspend fun install(): Result<State> {
        settings[Memory.lastTry(tool)] = now()
        val wasThere = installed.value != null
        return try {
            prepare()
            val least = synchronized(lock) { if (isResultWanted) LookingTime else Duration.ZERO }
            val isNew = lasting(least) { installNewest() }
            settings[Memory.lastUpdate(tool)] = now()
            Result.success(
                when {
                    !isNew -> State.UpToDate
                    wasThere -> State.Updated
                    else -> State.Installed
                },
            )
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Log.w("ToolUpdates", "$tool could not be updated", e)
            Result.failure(e)
        }
    }

    private val State.isAboutPython: Boolean
        get() {
            val problem = (this as? State.Failed)?.problem as? UpdateProblem.DoesNotStart
            return problem?.category?.isAboutPython == true
        }

    override suspend fun update(): TaskError? = begin().await().exceptionOrNull()?.toError()

    private fun Throwable.toError(): TaskError {
        val problem = UpdateProblem.of(this)
        val category =
            when (problem) {
                UpdateProblem.Offline,
                UpdateProblem.Refused -> ErrorCategory.Network

                UpdateProblem.PhoneFull -> ErrorCategory.StorageFull
                is UpdateProblem.DoesNotStart -> problem.category
                UpdateProblem.Damaged,
                is UpdateProblem.Unknown -> ErrorCategory.Unknown
            }
        val message = (problem as? UpdateProblem.DoesNotStart)?.message ?: message ?: toString()
        return TaskError.of(category, message, TaskError.Step.Install, tool)
    }

    override suspend fun repair(failedVersion: String, onUpdate: () -> Unit): ToolRepair.Result {
        if (!settings[Updates.SelfHealing]) return ToolRepair.Result.NotUpdated
        // It was updated for somebody else while this one was still trying.
        if (installed.value.orEmpty() != failedVersion) return ToolRepair.Result.Repaired
        // Several downloads can fail at the same time. All of them wait for the same update.
        val isAllowed = mayRepair() || state.value == State.Running
        if (!isAllowed) return ToolRepair.Result.NotUpdated
        onUpdate()
        val update = begin()
        settings[Memory.lastRepair(tool)] = now()
        return when {
            update.await().isFailure -> ToolRepair.Result.NotUpdated
            installed.value.orEmpty() == failedVersion -> ToolRepair.Result.NothingNewer
            else -> ToolRepair.Result.Repaired
        }
    }

    /**
     * Once a day, so ten failed downloads cause one update. A regular one that has failed does not
     * count. It may only have broken off because Android has stopped the app in the background, and
     * the program is as old as before.
     */
    private suspend fun mayRepair(): Boolean =
        hasPassed(Memory.lastUpdate(tool), 1.days) &&
            hasPassed(Memory.lastRepair(tool), 1.days) &&
            mayUseNetwork()

    /**
     * Updates if the time has come and nobody has to wait for it. If it fails, nobody needs to
     * know, and the next attempt is a day later. A program that nobody has installed stays away.
     */
    suspend fun updateIfDue() {
        val isDue =
            installed.value != null &&
                settings[Updates.Automatic] &&
                hasPassed(Memory.lastUpdate(tool), settings[Updates.Interval].duration) &&
                hasPassed(Memory.lastTry(tool), 1.days)
        if (isDue && mayUseNetwork() && !isBusy()) begin().await()
    }

    /** Also if [time] lies in the future, because then the clock was wrong. */
    private fun hasPassed(time: Setting<Long>, duration: Duration): Boolean =
        now() - settings[time] !in 0 until duration.inWholeMilliseconds

    private suspend fun mayUseNetwork(): Boolean {
        val network = networks.first()
        return network.isConnected && (!network.isMetered || settings[Connection.MobileData])
    }
}
