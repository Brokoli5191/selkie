package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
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
                    val config = File(own, "config.txt")
                    config.writeText(configFor(task, connection))
                    val urls = task.url.split(Regex("\\s+")).filter(String::isNotEmpty)
                    run(arguments.command(urls, config, results), task, updates)
                }
            } finally {
                if (results.exists()) files = results.readLines().distinct()
                // The configuration contains the login of the proxy.
                own.deleteRecursively()
                // Whatever was finished before the command was canceled is there as well.
                withContext(NonCancellable) { library.announce(files.map(::File)) }
            }
        if (output.succeeded) return TaskRunner.Result.Completed(files)
        return TaskRunner.Result.Failed(
            TaskError.of(
                YtDlpErrors.categoryOf(output.stderr),
                output.errorMessage(),
                TaskError.Step.Download,
            ),
        )
    }

    private fun configFor(task: Task, connection: ConnectionSettings): String =
        arguments.commandConfig(
            template = (task.job as Task.Job.Command).template.template,
            connection = connection,
            folder = folder(),
            restrictFilenames = restrictFilenames(),
        )

    private suspend fun run(
        command: List<String>,
        task: Task,
        updates: TaskRunner.Updates,
    ): ProcessOutput {
        val tracker = ProgressTracker()
        return logs.open(task.id).use { log ->
            ytDlp.run(command) { line ->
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
}
