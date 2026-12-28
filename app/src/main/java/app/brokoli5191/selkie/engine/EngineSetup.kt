package app.brokoli5191.selkie.engine

import android.content.Context
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.storage.writeAtomically
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Makes sure that the programs are there before something needs them. */
class EngineSetup(private val unpack: suspend () -> Unit) {
    private val mutex = Mutex()
    private var ready = false
    private val isAtWork = MutableStateFlow(false)

    /**
     * Whether it takes so long that somebody who waits may wonder why. Mostly everything is there
     * already, and finding that out takes only a moment.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val isSlow: Flow<Boolean> = isAtWork.mapLatest {
        if (it) delay(NOTICEABLE)
        it
    }

    /** Returns when the programs can run. If unpacking fails, the next call tries again. */
    suspend fun ensureReady() {
        mutex.withLock {
            if (ready) return
            isAtWork.value = true
            try {
                unpack()
            } finally {
                isAtWork.value = false
            }
            ready = true
        }
    }

    private companion object {
        val NOTICEABLE = 500.milliseconds
    }
}

/**
 * Unpacks Python, ffmpeg, aria2c and yt-dlp, about 130 MB. There is something to do at the first
 * start and after an update of the app that brings new ones.
 */
suspend fun unpackEngine(context: Context, runtime: PythonRuntime, ytDlp: InstalledYtDlp) =
    withContext(Dispatchers.IO) {
        YoutubeDL.init(context)
        FFmpeg.init(context)
        Aria2c.init(context)
        val starter =
            context.resources.openRawResource(R.raw.start_yt_dlp).use {
                it.readBytes().decodeToString()
            }
        // There may be no space left for a second copy.
        if (runCatching { runtime.starter.readText() }.getOrNull() != starter) {
            runtime.starter.writeAtomically(starter)
        }
        ytDlp.replaceIfOlder(BuildConfig.YT_DLP_VERSION) {
            context.resources.openRawResource(R.raw.ytdlp)
        }
    }
