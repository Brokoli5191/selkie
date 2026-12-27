package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.FileErrors
import app.brokoli5191.selkie.errors.YtDlpErrors
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.Staging
import java.io.File
import java.io.IOException

/** Downloads videos and music with yt-dlp. */
class MediaRunner(
    private val ytDlp: YtDlp,
    private val arguments: YtDlpArguments,
    private val connections: Connections,
    private val library: MediaLibrary,
    private val logs: TaskLogs,
    private val knownInfo: (url: String) -> File?,
    private val remember: suspend (MediaInfo, files: List<String>) -> Unit,
) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        val preferences = task.media.preferences
        val staging = library.staging(task.id, preferences.hiddenFolder)
        return logs.open(task.id).use { log ->
            var attempt = Attempt(task, preferences, staging, updates, log)
            attempt.run()
            if (!attempt.output.succeeded && SPONSORBLOCK_IS_DOWN in attempt.output.stderr) {
                // Better a video with its advertising than none at all.
                log.add("[selkie] SponsorBlock does not answer, trying again without it")
                val withoutIt = preferences.copy(sponsorBlock = "")
                attempt = Attempt(task, withoutIt, staging, updates, log)
                attempt.run()
            }
            finish(attempt)
        }
    }

    override suspend fun cleanUp(task: Task) {
        library.staging(task.id, task.media.preferences.hiddenFolder).delete()
        logs.delete(task.id)
    }

    private suspend fun finish(attempt: Attempt): TaskRunner.Result {
        val output = attempt.output
        if (!output.succeeded) {
            return attempt.failed(YtDlpErrors.categoryOf(output.stderr), output.errorMessage())
        }
        val info = attempt.media?.whole ?: attempt.task.info
        val preferences = attempt.preferences
        val files =
            try {
                library.publish(attempt.staging, info.isAudioOnly, preferences.hiddenFolder)
            } catch (e: IOException) {
                return attempt.failed(FileErrors.categoryOf(e), e.message.orEmpty())
            }
        if (files.isEmpty()) return attempt.failed(output.whyNothingWasDone(), output.stdout)

        attempt.staging.delete()
        if (!preferences.incognito) remember(info, files)
        return TaskRunner.Result.Completed(files)
    }

    /** One run of yt-dlp. */
    private inner class Attempt(
        val task: Task,
        val preferences: DownloadPreferences,
        val staging: Staging,
        private val updates: TaskRunner.Updates,
        private val log: TaskLogs.Log,
    ) {
        private val tracker = ProgressTracker(preferences.clips.sumOf { it.end - it.start })

        // A post with several videos has an announcement for each of them.
        private var announced = 0
        private var begun = 0

        /** What is downloaded, or null if yt-dlp did not get that far. */
        var media: AnnouncedMedia? = null
            private set

        lateinit var output: ProcessOutput
            private set

        suspend fun run() {
            staging.create()
            staging.info.delete()
            val item = task.media.item
            output = connections.use { connection ->
                val command =
                    arguments.download(
                        url = task.url,
                        item = item,
                        preferences = preferences,
                        connection = connection,
                        staging = staging,
                        known = if (item?.isPicked == true) null else knownInfo(task.url),
                    )
                ytDlp.run(command, ::follow)
            }
        }

        /** Returns false for lines that nobody wants to read afterwards. */
        private fun follow(line: String): Boolean {
            if (begun < announced) MediaInfoReader.read(staging.info, announced)?.let(::begin)
            if (ANNOUNCEMENT in line) {
                // It is written right after this line, so it can be read when the next one comes.
                announced++
                return false
            }
            tracker.update(line)?.let(updates::progress)
            if (ProgressParser.parse(line) != null) return false
            log.add(line)
            return true
        }

        private fun begin(media: AnnouncedMedia) {
            begun = announced
            tracker.begin(media)
            if (this.media == null) updates.found(media.whole)
            this.media = media
        }

        fun failed(category: ErrorCategory, message: String): TaskRunner.Result {
            val step = if (media == null) TaskError.Step.LookUp else TaskError.Step.Download
            // ffmpeg often does not say why it failed. A full phone is the most frequent reason.
            val isFull =
                category == ErrorCategory.Unknown && staging.root.usableSpace < ALMOST_FULL_BYTES
            return TaskRunner.Result.Failed(
                TaskError.of(if (isFull) ErrorCategory.StorageFull else category, message, step),
            )
        }
    }

    private companion object {
        const val ANNOUNCEMENT = """[info] Writing '{"info":"""
        const val SPONSORBLOCK_IS_DOWN = "Unable to communicate with SponsorBlock API"
        const val ALMOST_FULL_BYTES = 10_000_000L
    }
}

private val Task.media: Task.Job.Media
    get() = job as Task.Job.Media

/** The errors without the warnings, or everything if there is no line marked as an error. */
internal fun ProcessOutput.errorMessage(): String =
    stderr
        .lines()
        .filter { it.startsWith("ERROR: ") }
        .joinToString("\n") { it.removePrefix("ERROR: ") }
        .ifEmpty { stderr.ifBlank { stdout } }

/** yt-dlp was content, but there is no file. */
private fun ProcessOutput.whyNothingWasDone(): ErrorCategory =
    when {
        "has already been recorded in the archive" in stdout -> ErrorCategory.AlreadyInArchive
        "[download] Downloading playlist: " in stdout -> ErrorCategory.Playlist
        else -> ErrorCategory.Unknown
    }
