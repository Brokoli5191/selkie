package app.brokoli5191.selkie.engine

import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.withTimeoutOrNull

/** yt-dlp for the rest of the app. Everything that runs it goes through here. */
interface YtDlp {
    /**
     * Runs yt-dlp to its end, see [ProcessRunner.run]. Waits first if yt-dlp is being updated.
     *
     * @param arguments what the caller wants. How yt-dlp finds its helpers is added here.
     */
    suspend fun run(
        arguments: List<String>,
        directory: File? = null,
        onLine: (String) -> Boolean = { true },
    ): ProcessOutput
}

/**
 * @param cache the folder in which yt-dlp keeps what it has found out about websites
 * @param compiled the folder in which `start_yt_dlp.py` keeps what Python has made of yt-dlp
 */
class PythonYtDlp(
    private val processes: ProcessRunner,
    private val runtime: PythonRuntime,
    private val gate: YtDlpGate,
    val cache: File,
    private val compiled: File,
    private val setup: EngineSetup,
) : YtDlp {
    private val environment = runtime.environment + ("COMPILED_YT_DLP" to compiled.path)

    override suspend fun run(
        arguments: List<String>,
        directory: File?,
        onLine: (String) -> Boolean,
    ): ProcessOutput {
        val command = start(runtime.ytDlp) + helpers() + arguments
        return gate.runPython(setup, onLine) {
            processes.run(command, environment, directory = directory, onLine = onLine)
        }
    }

    /**
     * Starts yt-dlp for a moment if Python has not compiled it yet, for example after an update of
     * the app. Otherwise, the first download would have to wait for that.
     */
    suspend fun compile() {
        setup.ensureReady()
        if (compiled.list().isNullOrEmpty()) {
            // Nobody needs it yet, so a Python that does not start is nothing to repair here.
            gate.use { withTimeoutOrNull(1.minutes) { version(runtime.ytDlp) } }
        }
    }

    /** Starts another yt-dlp file than the one in use. */
    suspend fun tryOut(candidate: File): ProcessOutput =
        gate.runPython(setup) { version(candidate) }

    private suspend fun version(ytDlp: File): ProcessOutput =
        processes.run(start(ytDlp) + "--version", environment)

    private fun start(ytDlp: File) = listOf(runtime.python, runtime.starter.path, ytDlp.path)

    private fun helpers(): List<String> =
        listOf(
            // yt-dlp also looks for a configuration in the download folder, where other apps can
            // write. Files given with --config-locations are read all the same.
            "--ignore-config",
            // Selkie looks for updates itself, yt-dlp need not warn that it is old.
            "--no-update",
            // Without a folder, the YouTube player would be taken apart again for every video.
            "--cache-dir",
            cache.path,
            // YouTube hides its links behind JavaScript.
            "--js-runtimes",
            "quickjs:${runtime.quickJs}",
            "--ffmpeg-location",
            runtime.ffmpeg,
        )
}
