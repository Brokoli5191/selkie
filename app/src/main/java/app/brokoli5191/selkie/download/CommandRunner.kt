package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.YtDlpErrors
import app.brokoli5191.selkie.storage.MediaLibrary
import java.io.File
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Runs yt-dlp with a command that the user wrote.
 *
 * @param savedCommand finds a command by its ID, or null if somebody has deleted it
 */
class CommandRunner(
    private val ytDlp: YtDlp,
    private val arguments: YtDlpArguments,
    private val connections: Connections,
    private val folder: () -> File?,
    private val restrictFilenames: () -> Boolean,
    private val library: MediaLibrary,
    private val logs: TaskLogs,
    private val temporary: File,
    private val savedCommand: suspend (id: Int) -> CommandTemplate?,
) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        // One folder per task, so that commands which run at the same time do not get mixed up.
        val own = File(temporary, task.id)
        val results = File(own, "results.txt")
        val urls = task.url.split(Regex("\\s+")).filter(String::isNotEmpty)
        var videos = urls.size
        var files = emptyList<String>()
        val output =
            try {
                own.mkdirs()
                connections.use { connection ->
                    val config = File(own, "config.txt")
                    config.writeText(configFor(task, urls, connection))
                    val again = (task.job as Task.Job.Command).again
                    val command = arguments.command(urls, config, results, again)
                    run(command, workingDirectory(own), task, updates) { videos += videosIn(it) }
                }
            } finally {
                if (results.exists()) files = results.readLines().distinct()
                // The configuration contains the login of the proxy.
                own.deleteRecursively()
                // Whatever was finished before the command was canceled is there as well.
                withContext(NonCancellable) { library.announce(files.map(::File)) }
            }
        val errors = output.stderr.lineSequence().count { it.startsWith("ERROR:") }
        val isDone = output.succeeded || (output.exitCode == ENDED_EARLY && errors == 0)
        val category =
            when {
                !isDone -> YtDlpErrors.categoryOf(output.stderr, output.stdout)
                files.isEmpty() && output.saysIsInArchive -> ErrorCategory.AlreadyInArchive
                else -> return TaskRunner.Result.Completed(files)
            }
        val error =
            TaskError.of(
                category,
                output.errorMessage(),
                TaskError.Step.Download,
                mayBeOutdated = YtDlpErrors.mayBeOutdated(output.stderr, output.stdout),
                asksForBreak = YtDlpErrors.asksForBreak(output.stderr),
            )
        // One video can have several errors, and one that is there can have some as well, for
        // example from --exec. So no more have failed than are missing. Several formats of one
        // video share its name.
        val missing = videos - files.distinctBy { it.substringBeforeLast('.') }.size
        val failed = minOf(errors, missing)
        // One video that fails must not hide that the others are there.
        val partial =
            TaskError.Partial(saved = files.size, failed = failed).takeIf {
                files.isNotEmpty() && failed > 0
            }
        return TaskRunner.Result.Failed(error.copy(partial = partial))
    }

    /**
     * How many videos there are more after [line]. A link to a playlist stands for its entries, and
     * those can be playlists as well.
     */
    private fun videosIn(line: String): Int =
        when {
            PLAYLIST.containsMatchIn(line) -> -1
            ENTRY.containsMatchIn(line) -> 1
            else -> 0
        }

    /**
     * Where relative paths lead, for example that of `--download-archive done.txt`: to the files of
     * the command, or else to its own folder.
     */
    private fun workingDirectory(own: File): File =
        folder()?.takeIf { it.isDirectory || it.mkdirs() } ?: own

    private suspend fun configFor(
        task: Task,
        urls: List<String>,
        connection: ConnectionSettings,
    ): String {
        val job = task.job as Task.Job.Command
        return arguments.commandConfig(
            urls = urls,
            template = textOf(job.template, task),
            // The setting can have changed since then.
            connection = if (job.incognito) connection.copy(archive = null) else connection,
            folder = folder(),
            restrictFilenames = restrictFilenames(),
        )
    }

    /**
     * Whoever starts a command again may have corrected it before that, so it runs the way it is
     * saved now. The name has to be the same, because after a backup was restored, the ID can
     * belong to another one.
     */
    private suspend fun textOf(template: CommandTemplate, task: Task): String {
        val wasStartedAgain = task.queuedAt != task.createdAt
        val saved = if (wasStartedAgain) savedCommand(template.id) else null
        return (saved?.takeIf { it.name == template.name } ?: template).template
    }

    private suspend fun run(
        command: List<String>,
        directory: File,
        task: Task,
        updates: TaskRunner.Updates,
        onLine: (String) -> Unit,
    ): ProcessOutput {
        val tracker = ProgressTracker()
        return logs.open(task.id).use { log ->
            ytDlp.run(command, directory) { line ->
                onLine(line)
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
        val PLAYLIST = Regex("""^\[download] Downloading (?:playlist|multi_video): """)
        val ENTRY = Regex("""^\[download] Downloading item \d+ of """)

        /** What yt-dlp ends with if the command has stopped it, for example by --max-downloads. */
        const val ENDED_EARLY = 101
    }
}
