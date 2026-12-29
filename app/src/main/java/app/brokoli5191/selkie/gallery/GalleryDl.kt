package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.ProcessRunner
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.engine.YtDlpGate
import app.brokoli5191.selkie.engine.runPython
import app.brokoli5191.selkie.errors.GalleryDlErrors
import java.io.File
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** gallery-dl for the rest of the app. Everything that runs it goes through here. */
interface GalleryDl {
    /** Null if it is not installed. */
    val version: StateFlow<String?>

    /**
     * Runs gallery-dl to its end, see [ProcessRunner.run].
     *
     * It can wait for a website without end. If it says nothing for too long, or if it takes longer
     * than [limit], it is stopped, and the exit code is [GalleryDlErrors.STALLED].
     *
     * @throws GalleryDlMissingException if it is not installed
     */
    suspend fun run(
        arguments: List<String>,
        limit: Duration = Duration.INFINITE,
        answer: ((String) -> Unit)? = null,
        onLine: (String) -> Boolean = { true },
    ): ProcessOutput
}

/**
 * Starts gallery-dl with the Python that came with the app, the same way as yt-dlp. It is always a
 * process of its own.
 */
class PythonGalleryDl(
    private val processes: ProcessRunner,
    private val runtime: PythonRuntime,
    private val installed: InstalledGalleryDl,
    private val gate: YtDlpGate,
    private val patience: Duration = 90.seconds,
    private val repair: suspend () -> Unit = {},
    private val prepare: suspend () -> Unit,
) : GalleryDl, GalleryDlInstaller.Python {

    override val version: StateFlow<String?> = installed.version

    override suspend fun run(
        arguments: List<String>,
        limit: Duration,
        answer: ((String) -> Unit)?,
        onLine: (String) -> Boolean,
    ): ProcessOutput {
        prepare()
        return installed.use { packages ->
            installed.home.mkdirs()
            // gallery-dl leaves some videos to yt-dlp, which it reads from the file in use.
            gate.runPython(repair) {
                supervise(limit, onLine) { python(packages, MODULE + arguments, answer, it) }
            }
        }
    }

    override suspend fun version(): PackageVersion {
        prepare()
        val answer = processes.run(listOf(runtime.python, "--version"), runtime.environment)
        // "Python 3.12.11"
        return PackageVersion.parse(answer.stdout.trim().substringAfterLast(' '))
            ?: throw IOException(
                "Python does not start: ${answer.stderr.ifBlank { answer.stdout }}",
            )
    }

    override suspend fun compile(packages: File) {
        python(packages, listOf("-m", "compileall", "-q", packages.path))
    }

    override suspend fun tryOut(packages: File): ProcessOutput =
        python(packages, MODULE + "--version")

    private suspend fun python(
        packages: File,
        arguments: List<String>,
        answer: ((String) -> Unit)? = null,
        onLine: (String) -> Boolean = { true },
    ): ProcessOutput =
        processes.run(
            command = listOf(runtime.python) + arguments,
            environment =
                runtime.environment +
                    mapOf(
                        "PYTHONPATH" to "$packages:${runtime.ytDlp}",
                        // Otherwise, news about a file would arrive with those about the next one.
                        "PYTHONUNBUFFERED" to "1",
                    ),
            answer = answer,
            onLine = onLine,
        )

    private suspend fun supervise(
        limit: Duration,
        onLine: (String) -> Boolean,
        run: suspend (onLine: (String) -> Boolean) -> ProcessOutput,
    ): ProcessOutput = coroutineScope {
        val signs = Channel<Unit>(Channel.CONFLATED)
        // The output of a stopped process is lost, and its last words can tell the reason.
        val lastWords = ArrayDeque<String>()
        val process = async {
            run { line ->
                signs.trySend(Unit)
                onLine(line).also { keep ->
                    if (!keep) return@also
                    if (lastWords.size == MAX_LAST_WORDS) lastWords.removeFirst()
                    lastWords += line
                }
            }
        }
        var reason = ""
        val supervisor = launch {
            val silence =
                withTimeoutOrNull(limit) {
                    do {
                        val sign = withTimeoutOrNull(patience) { signs.receive() }
                    } while (sign != null)
                    "has said nothing for ${patience.inWholeSeconds} seconds"
                }
            reason = silence ?: "was not done after ${limit.inWholeSeconds} seconds"
            process.cancel()
        }
        process.join()
        supervisor.cancel()
        if (reason.isNotEmpty() && process.isCancelled) {
            // Without this there would be no word about it anywhere.
            val end = "[selkie][info] gallery-dl $reason, so Selkie has stopped it"
            if (onLine(end)) lastWords += end
            ProcessOutput(GalleryDlErrors.STALLED, stderr = lastWords.joinToString("\n"))
        } else process.await()
    }

    private companion object {
        val MODULE = listOf("-m", "gallery_dl")
        const val MAX_LAST_WORDS = 1000
    }
}
