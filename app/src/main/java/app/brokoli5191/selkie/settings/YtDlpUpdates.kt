package app.brokoli5191.selkie.settings

import android.util.Log
import app.brokoli5191.selkie.download.Downloader
import app.brokoli5191.selkie.engine.EngineSetup
import app.brokoli5191.selkie.engine.YtDlpChannel
import app.brokoli5191.selkie.engine.YtDlpUpdater
import app.brokoli5191.selkie.util.PreferenceUtil
import app.brokoli5191.selkie.util.PreferenceUtil.getBoolean
import app.brokoli5191.selkie.util.PreferenceUtil.getInt
import app.brokoli5191.selkie.util.PreferenceUtil.getLong
import app.brokoli5191.selkie.util.PreferenceUtil.updateLong
import app.brokoli5191.selkie.util.YT_DLP_AUTO_UPDATE
import app.brokoli5191.selkie.util.YT_DLP_NIGHTLY
import app.brokoli5191.selkie.util.YT_DLP_UPDATE_CHANNEL
import app.brokoli5191.selkie.util.YT_DLP_UPDATE_INTERVAL
import app.brokoli5191.selkie.util.YT_DLP_UPDATE_TIME
import kotlin.coroutines.cancellation.CancellationException

/** Decides when yt-dlp is updated, following the settings. [YtDlpUpdater] knows how. */
class YtDlpUpdates(
    private val updater: YtDlpUpdater,
    private val setup: EngineSetup,
    private val downloader: Downloader,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /**
     * Updates now, or as soon as no download is running.
     *
     * @return false if the newest version is in use already
     */
    suspend fun update(): Boolean {
        setup.ensureReady()
        val isNewer = updater.update(channel())
        YT_DLP_UPDATE_TIME.updateLong(now())
        return isNewer
    }

    /**
     * Updates if the time has come and nobody has to wait for it. If it fails, nobody needs to
     * know.
     */
    suspend fun updateIfDue() {
        val isDue = now() >= YT_DLP_UPDATE_TIME.getLong() + YT_DLP_UPDATE_INTERVAL.getLong()
        if (!YT_DLP_AUTO_UPDATE.getBoolean() || !isDue) return
        if (!PreferenceUtil.isNetworkAvailableForDownload()) return
        if (downloader.tasks.value.any { it.state.isRunning }) return
        try {
            update()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("YtDlpUpdates", "The automatic update of yt-dlp failed", e)
        }
    }

    private fun channel(): YtDlpChannel =
        if (YT_DLP_UPDATE_CHANNEL.getInt() == YT_DLP_NIGHTLY) YtDlpChannel.Nightly
        else YtDlpChannel.Stable
}
