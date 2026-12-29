package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.YtDlpErrors
import app.brokoli5191.selkie.storage.MediaLibrary
import java.io.File
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Runs yt-dlp with a command that the user wrote. */
class CommandRunner(
    private val ytDlp: YtDlp,
    private val arguments: YtDlpArguments,
    private val connections: Connections,
    private val folder: () -> File?,
    private val restrictFilenames: () -> Boolean,
    private val library: MediaLibrary,
    private val logs: TaskLogs,
    private val temporary: File,
) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        // One folder per task, so that commands which run at the same time do not get mixed up.
        val own = File(temporary, task.id)
        val results = File(own, "results.txt")
        var files = emptyList<String>()
        val output =
            try {
                own.mkdirs()
                connections.use { connection ->
                    val urls = task.url.split(Regex("\\s+")).filter(String::isNotEmpty)
                    val config = File(own, "config.txt")
                    config.writeText(configFor(task, urls, connection))
                    val again = (task.job as Task.Job.Command).again
                    val command = arguments.command(urls, config, results, again)
                    run(command, workingDirectory(own), task, updates)
                }
            } finally {
                if (results.exists()) files = results.readLines().distinct()
                // The configuration contains the login of the proxy.
                own.deleteRecursively()
                // Whatever was finished before the command was canceled is there as well.
                withContext(NonCancellable) { library.announce(files.map(::File)) }
            }
        val category =
            when {
                !output.succeeded -> YtDlpErrors.categoryOf(output.stderr, output.stdout)
                files.isEmpty() && output.saysIsInArchive -> ErrorCategory.AlreadyInArchive
                else -> return TaskRunner.Result.Completed(files)
            }
        val error = TaskError.of(category, output.errorMessage(), TaskError.Step.Download)
        // One entry of a playlist that fails must not hide that the others are there.
        val partial =
            TaskError.Partial(saved = files.size, failed = output.failedEntries).takeIf {
                files.isNotEmpty() && it.failed > 0 && output.isOfPlaylist
            }
        return TaskRunner.Result.Failed(error.copy(partial = partial))
    }

    private val ProcessOutput.isOfPlaylist: Boolean
        get() = PLAYLIST_ENTRY.containsMatchIn(stdout)

    /** yt-dlp can report several errors for one video, which it names in front of each. */
    private val ProcessOutput.failedEntries: Int
        get() {
            val errors =
                stderr
                    .lineSequence()
                    .filter { it.startsWith("ERROR:") }
                    .map { it.removePrefix("ERROR:").trim() }
                    .filterNot(YtDlpErrors.FOLLOW_UP::containsMatchIn)
                    .toList()
            val (named, others) = errors.partition(VIDEO::containsMatchIn)
            return named.distinctBy { VIDEO.find(it)?.value }.size + others.size
        }

    /**
     * Where relative paths lead, for example that of `--download-archive done.txt`: to the files of
     * the command, or else to its own folder.
     */
    private fun workingDirectory(own: File): File =
        folder()?.takeIf { it.isDirectory || it.mkdirs() } ?: own

    private fun configFor(
        task: Task,
        urls: List<String>,
        connection: ConnectionSettings,
    ): String {
        val job = task.job as Task.Job.Command
        return arguments.commandConfig(
            urls = urls,
            template = job.template.template,
            // The setting can have changed since then.
            connection = if (job.incognito) connection.copy(archive = null) else connection,
            folder = folder(),
            restrictFilenames = restrictFilenames(),
        )
    }

    private suspend fun run(
        command: List<String>,
        directory: File,
        task: Task,
        updates: TaskRunner.Updates,
    ): ProcessOutput {
        val tracker = ProgressTracker()
        return logs.open(task.id).use { log ->
            ytDlp.run(command, directory) { line ->
                tracker.update(line)?.let(updates::progress)
                val progress = ProgressParser.parse(line)
                // The last line about a file says how long it took, so that one stays.
                val isNews =
                    progress == null || (progress as? ProgressLine.Transfer)?.fraction == 1f
                if (isNews) log.add(line)
                isNews
            }
        }
    }

    override suspend fun cleanUp(task: Task) = logs.delete(task.id)

    /**
     * Deletes what is left of commands that Android has ended together with the app.
     *
     * @param activeIds is asked after the folders are known, otherwise a command that begins right
     *   now could lose its own
     */
    fun deleteLeftovers(activeIds: () -> Set<String>) {
        val folders = temporary.listFiles().orEmpty()
        val active = activeIds()
        folders.filter { it.name !in active }.forEach(File::deleteRecursively)
    }

    private companion object {
        val PLAYLIST_ENTRY =
            Regex("""^\[download] Downloading item \d+ of """, RegexOption.MULTILINE)
        /** For example "[youtube] dQw4w9WgXcQ:". */
        val VIDEO = Regex("""^\[[^]]+] [^\s:]+:""")
    }
}
