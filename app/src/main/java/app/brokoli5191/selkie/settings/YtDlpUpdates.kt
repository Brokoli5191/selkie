package app.brokoli5191.selkie.settings

import android.util.Log
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.net.NetworkState
import app.brokoli5191.selkie.update.UpdateProblem
import kotlin.coroutines.cancellation.CancellationException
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
    /** Returns when there is a yt-dlp that can be replaced. */
    private val prepare: suspend () -> Unit,
    private val isBusy: () -> Boolean,
    private val networks: Flow<NetworkState>,
    private val now: () -> Long = System::currentTimeMillis,
) {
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

    /** Updates because the user wants it. It goes on when the user leaves the screen. */
    fun start() {
        val before = state.value
        if (before == State.Running || !mutableState.compareAndSet(before, State.Running)) return
        scope.launch {
            mutableState.value =
                try {
                    if (update()) State.Updated else State.UpToDate
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("YtDlpUpdates", "The update of yt-dlp failed", e)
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
    suspend fun update(): Boolean {
        prepare()
        val isNewer = updater.update(settings[Updates.Channel])
        settings[Memory.YtDlpUpdate] = now()
        return isNewer
    }

    /**
     * Updates if the time has come and nobody has to wait for it. If it fails, nobody needs to
     * know.
     */
    suspend fun updateIfDue() {
        val interval = settings[Updates.Interval].duration.inWholeMilliseconds
        if (!settings[Updates.YtDlp] || now() < settings[Memory.YtDlpUpdate] + interval) return
        val network = networks.first()
        if (!network.isConnected || network.isMetered && !settings[Connection.MobileData]) return
        if (isBusy()) return
        try {
            update()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("YtDlpUpdates", "The automatic update of yt-dlp failed", e)
        }
    }
}
