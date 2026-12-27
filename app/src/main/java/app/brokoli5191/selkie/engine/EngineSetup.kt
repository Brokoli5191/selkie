package app.brokoli5191.selkie.engine

import android.content.Context
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.R
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Unpacks Python, ffmpeg, aria2c and yt-dlp at the first start and after an update of the app. */
class EngineSetup(private val context: Context, private val ytDlp: InstalledYtDlp) {
    private val mutex = Mutex()
    private var ready = false

    /** Returns when the programs can run. If unpacking fails, the next call tries again. */
    suspend fun ensureReady() {
        mutex.withLock {
            if (ready) return
            withContext(Dispatchers.IO) {
                YoutubeDL.init(context)
                FFmpeg.init(context)
                Aria2c.init(context)
                ytDlp.replaceIfOlder(BuildConfig.YT_DLP_VERSION) {
                    context.resources.openRawResource(R.raw.ytdlp)
                }
            }
            ready = true
        }
    }
}
