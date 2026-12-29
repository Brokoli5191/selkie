package app.brokoli5191.selkie.engine

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import app.brokoli5191.selkie.BuildConfig
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.storage.writeAtomically
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Makes sure that the programs are there before something needs them.
 *
 * @param startsPython whether Python starts with what has been unpacked
 * @param unpackAgain replaces everything that is there
 */
class EngineSetup(
    private val startsPython: suspend () -> Boolean = { true },
    private val unpackAgain: suspend () -> Unit = {},
    private val unpack: suspend () -> Unit,
) {
    private val mutex = Mutex()
    private var ready = false
    private val isAtWork = MutableStateFlow(false)

    /** Whether [repair] may unpack everything. One time is free. */
    @Volatile private var mayUnpack = true

    /** Whether somebody has asked for another try, and Python has not started since then. */
    @Volatile private var isWanted = false

    /**
     * Whether it takes so long that somebody who waits may wonder why. Mostly everything is there
     * already, and finding that out takes only a moment.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val isSlow: Flow<Boolean> = isAtWork.mapLatest {
        if (it) delay(NOTICEABLE)
        it
    }

    /**
     * Returns when the programs can run. If unpacking fails, the next call tries again.
     *
     * @throws NotUnpackedException if it fails
     */
    suspend fun ensureReady() {
        mutex.withLock {
            if (ready) return
            work(unpack)
            if (!startsPython()) repairOnce()
            ready = true
        }
    }

    /**
     * Unpacks everything again, because Android could not load Python. That it was there before
     * says nothing: files of it can be missing or damaged. If this does not help, they are not the
     * reason, and Selkie does not do it with every download. But whoever [asks][allowUnpacking] for
     * another try gets one.
     *
     * @return whether somebody has asked for it
     * @throws NotUnpackedException if it fails
     */
    suspend fun repair(): Boolean = mutex.withLock {
        repairOnce()
        isWanted
    }

    /**
     * Somebody has read that Python does not start and wants to try again. Without new files, that
     * would end in the same way. Whoever asks while everything is being unpacked gets what comes of
     * that, so several taps do not mean several times.
     */
    fun allowUnpacking() {
        if (isAtWork.value) return
        mayUnpack = true
        isWanted = true
    }

    /** From now on, a Python that does not start is news again. */
    fun pythonHasStarted() {
        isWanted = false
    }

    private suspend fun repairOnce() {
        if (!mayUnpack) return
        mayUnpack = false
        // If the phone is full, the next one who needs the programs has to unpack them.
        ready = false
        work(unpackAgain)
        ready = true
    }

    private suspend fun work(unpack: suspend () -> Unit) {
        isAtWork.value = true
        try {
            unpack()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw NotUnpackedException(e, isWanted)
        } finally {
            isAtWork.value = false
        }
    }

    private companion object {
        val NOTICEABLE = 500.milliseconds
    }
}

/**
 * Unpacks Python, ffmpeg, aria2c and yt-dlp, about 130 MB. There is something to do at the first
 * start and after an update of the app that brings new ones.
 *
 * @param isDamaged whether everything has to be replaced that is there already
 */
suspend fun unpackEngine(
    context: Context,
    runtime: PythonRuntime,
    ytDlp: InstalledYtDlp,
    isDamaged: Boolean = false,
) =
    withContext(Dispatchers.IO) {
        if (isDamaged) forgetPackages(context)
        YoutubeDL.init(context)
        FFmpeg.init(context)
        Aria2c.init(context)
        // Otherwise, a phone that cannot run Python would unpack it at every start of the app.
        if (isDamaged) runtime.markAsTried()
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

/**
 * Makes the library unpack everything again. It looks for something to do only once in each
 * process, and it leaves alone what it has noted as unpacked. With these notes, a folder would stay
 * half empty for good if Android ends the app in the meantime.
 */
internal fun forgetPackages(context: Context) {
    context.getSharedPreferences("youtubedl-android", Context.MODE_PRIVATE).edit(commit = true) {
        clear()
    }
    for (library in listOf(YoutubeDL, FFmpeg, Aria2c)) {
        library.javaClass.getDeclaredField("initialized").run {
            isAccessible = true
            setBoolean(null, false)
        }
    }
}

/** Whether Python starts. That takes a moment, so it is tried once after each unpacking. */
suspend fun startsPython(runtime: PythonRuntime, processes: ProcessRunner): Boolean {
    if (runtime.tried.exists()) return true
    return try {
        requireStart("Python", 1.minutes) {
            // This takes its standard library and OpenSSL as well, and yt-dlp needs both.
            processes.run(listOf(runtime.python, "-c", "import ssl"), runtime.environment)
        }
        runtime.markAsTried()
        true
    } catch (e: DoesNotStartException) {
        Log.w("EngineSetup", "Unpacking everything once more", e)
        false
    }
}

/** The library deletes this together with the old Python before it unpacks a new one. */
private val PythonRuntime.tried: File
    get() = File(packages, "python/tried")

/** If there is no space for it, Python is only tried once more at the next start. */
private fun PythonRuntime.markAsTried() {
    runCatching { tried.createNewFile() }
}
