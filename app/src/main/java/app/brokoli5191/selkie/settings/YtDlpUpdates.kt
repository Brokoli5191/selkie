package app.brokoli5191.selkie.settings

import android.util.Log
import app.brokoli5191.selkie.download.YtDlpRepair
import app.brokoli5191.selkie.engine.InstalledYtDlp
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.update.UpdateProblem
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Decides when yt-dlp is updated, following the settings. [YtDlpUpdater] knows how. */
class YtDlpUpdates(
    private val scope: CoroutineScope,
    private val settings: Settings,
    private val updater: YtDlpUpdater,
    private val installed: InstalledYtDlp,
    /** Returns when there is a yt-dlp that can be replaced. */
    private val prepare: suspend () -> Unit,
    private val isBusy: () -> Boolean,
    private val networks: Flow<NetworkState>,
    private val now: () -> Long = System::currentTimeMillis,
) : YtDlpRepair {
    /** What became of an update that the user asked for. */
    sealed interface State {
        data object Idle : State

        data object Running : State

        data object UpToDate : State

        data object Updated : State

        data class Failed(val problem: UpdateProblem) : State
    }

    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()

    private val running = AtomicInteger()

    override val version: String
        get() = installed.version.value

    /** Updates because the user wants it. It goes on when the user leaves the screen. */
    fun start() {
        val before = state.value
        if (before == State.Running || !mutableState.compareAndSet(before, State.Running)) return
        scope.launch {
            mutableState.value =
                try {
                    if (installNewest()) State.Updated else State.UpToDate
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "The update of yt-dlp failed", e)
                    State.Failed(UpdateProblem.of(e))
                }
        }
    }

    /** Forgets what became of the last update, because the user wants another kind of versions. */
    fun forgetResult() {
        mutableState.update { if (it == State.Running) it else State.Idle }
    }

    /**
     * Updates now, or as soon as no download is running.
     *
     * @return false if the newest version is in use already
     */
    private suspend fun installNewest(): Boolean {
        running.incrementAndGet()
        try {
            settings[Memory.YtDlpTry] = now()
            prepare()
            val isNewer = updater.update(settings[Updates.Channel])
            settings[Memory.YtDlpUpdate] = now()
            return isNewer
        } finally {
            running.decrementAndGet()
        }
    }

    override suspend fun update(): Boolean =
        try {
            installNewest()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "yt-dlp could not be updated", e)
            false
        }

    override suspend fun repair(failedVersion: String, onUpdate: () -> Unit): YtDlpRepair.Result {
        if (!settings[Updates.SelfHealing]) return YtDlpRepair.Result.NotUpdated
        // It was updated for somebody else while this one was still trying.
        if (version != failedVersion) return YtDlpRepair.Result.Repaired
        // Several downloads can fail at the same time. All of them wait for the same update.
        val isAllowed = running.get() > 0 || hasPassed(Memory.YtDlpTry, 1.days) && mayUseNetwork()
        if (!isAllowed) return YtDlpRepair.Result.NotUpdated
        onUpdate()
        return when {
            !update() -> YtDlpRepair.Result.NotUpdated
            version == failedVersion -> YtDlpRepair.Result.NothingNewer
            else -> YtDlpRepair.Result.Repaired
        }
    }

    /**
     * Updates if the time has come and nobody has to wait for it. If it fails, nobody needs to
     * know.
     */
    suspend fun updateIfDue() {
        val isDue =
            settings[Updates.YtDlp] &&
                hasPassed(Memory.YtDlpUpdate, settings[Updates.Interval].duration)
        if (isDue && mayUseNetwork() && !isBusy()) update()
    }

    /** Also if [time] lies in the future, because then the clock was wrong. */
    private fun hasPassed(time: Setting<Long>, duration: Duration): Boolean =
        now() - settings[time] !in 0 until duration.inWholeMilliseconds

    private suspend fun mayUseNetwork(): Boolean {
        val network = networks.first()
        return network.isConnected && (!network.isMetered || settings[Connection.MobileData])
    }

    private companion object {
        const val TAG = "YtDlpUpdates"
    }
}
