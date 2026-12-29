package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.ProcessRunner
import app.brokoli5191.selkie.engine.ProcessTree
import app.brokoli5191.selkie.engine.PythonRuntime
import app.brokoli5191.selkie.engine.SystemProcessRunner
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue

/** Runs [command] to its end and returns what it has printed. */
internal fun start(command: List<String>): String {
    val process = ProcessBuilder(command).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().readText().trim()
    check(process.waitFor() == 0) { "$command: $output" }
    return output
}

/** Skips the tests of a class on computers without [program]. */
internal fun need(program: String, command: List<String>) {
    val works = runCatching { start(command) }.isSuccess
    // On GitHub nobody would notice that the tests are skipped.
    if (System.getenv("CI") != null) assertTrue("$program is missing", works)
    assumeTrue("$program is missing", works)
}

/** The lines that ffprobe prints about [entries] of a file. */
internal fun probe(file: File, entries: String, vararg options: String): List<String> =
    start(
            listOf("ffprobe", "-v", "error", "-of", "default=nw=1:nk=1") +
                options +
                listOf("-show_entries", entries, file.path),
        )
        .lines()
        .filter(String::isNotEmpty)

internal val FFMPEG = listOf("ffmpeg", "-v", "error", "-y")

/** The yt-dlp that comes with the app, or another one that Gradle got with `-PytDlp`. */
internal val YT_DLP
    get() = startYtDlp(File(System.getProperty("ytDlp")!!))

/** Starts yt-dlp like the app does. */
internal fun startYtDlp(file: File): List<String> =
    // Some tests run it in another folder.
    listOf("env", "COMPILED_YT_DLP=" + File("build/tmp/compiled-yt-dlp").absolutePath) +
        listOf("python3", File("src/main/res/raw/start_yt_dlp.py").absolutePath, file.path) +
        listOf("--ignore-config", "--no-cache-dir")

/** The machine may have a proxy of its own, which cannot reach a server in a test. */
internal val WITHOUT_PROXY = mapOf("no_proxy" to "127.0.0.1", "NO_PROXY" to "127.0.0.1")

/** Starts programs like the app does, only that it is not Android that stops them. */
internal fun realProcesses() =
    SystemProcessRunner(
        ProcessTree(kill = { pid -> ProcessBuilder("kill", "-9", "$pid").start().waitFor() }),
    )

/** Uses the ffmpeg of this computer instead of the one in the app. */
internal fun realRecordings(prepare: suspend () -> Unit = {}): Recordings {
    val runtime = PythonRuntime(File("/lib"), File("/packages"), File("/yt-dlp"), File("/tmp"))
    val ffmpeg =
        object : ProcessRunner {
            private val processes = realProcesses()

            override suspend fun run(
                command: List<String>,
                environment: Map<String, String>,
                answer: ((String) -> Unit)?,
                directory: File?,
                onLine: (String) -> Boolean,
            ): ProcessOutput {
                check(command.first() == runtime.ffmpeg)
                return processes.run(
                    listOf("ffmpeg") + command.drop(1),
                    emptyMap(),
                    answer,
                    directory,
                    onLine,
                )
            }
        }
    return Recordings(ffmpeg, runtime, prepare)
}
