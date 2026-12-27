package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.FileErrors
import app.brokoli5191.selkie.errors.YtDlpErrors
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.Staging
import java.io.File
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Downloads videos and music with yt-dlp. */
class MediaRunner(
    private val ytDlp: YtDlp,
    private val arguments: YtDlpArguments,
    private val connections: Connections,
    private val library: MediaLibrary,
    private val logs: TaskLogs,
    private val knownInfo: (url: String) -> File?,
    private val remember: suspend (Task, MediaInfo, files: List<String>) -> Unit,
) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        val preferences =
            // Some websites have only sound, and that shall get a cover and tags like all music.
            if (task.info.isAudioOnly) task.media.preferences.copy(type = MediaType.Audio)
            else task.media.preferences
        val staging = library.staging(task.id, preferences.hiddenFolder)
        try {
            staging.create()
        } catch (e: IOException) {
            return cannotSave(e)
        }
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
            val output = attempt.output
            if (output.succeeded) {
                // If the task is canceled now, it is too late: a file that is already in the folder
                // of the user has to be in the history as well.
                withContext(NonCancellable) { save(attempt) }
            } else {
                attempt.failed(YtDlpErrors.categoryOf(output.stderr), output.errorMessage())
            }
        }
    }

    override suspend fun cleanUp(task: Task) {
        library.staging(task.id, task.media.preferences.hiddenFolder).delete()
        logs.delete(task.id)
    }

    private suspend fun save(attempt: Attempt): TaskRunner.Result {
        val info = attempt.media?.whole ?: attempt.task.info
        val preferences = attempt.preferences
        val files =
            try {
                library.publish(attempt.staging, info.isAudioOnly, preferences.hiddenFolder)
            } catch (e: IOException) {
                return cannotSave(e)
            } catch (e: SecurityException) {
                // The folder was chosen with the file picker, and Selkie may not use it any more.
                return cannotSave(e)
            }
        if (files.isEmpty()) {
            return attempt.failed(attempt.output.whyNothingWasDone(), attempt.output.stdout)
        }
        attempt.staging.delete()
        // The file is there. That counts more than a history that cannot be written.
        if (!preferences.incognito) runCatching { remember(attempt.task, info, files) }
        return TaskRunner.Result.Completed(files)
    }

    private fun cannotSave(e: Exception) =
        TaskRunner.Result.Failed(
            TaskError.of(FileErrors.categoryOf(e), e.message.orEmpty(), TaskError.Step.Download),
        )

    /** One run of yt-dlp. */
    private inner class Attempt(
        val task: Task,
        val preferences: DownloadPreferences,
        val staging: Staging,
        private val updates: TaskRunner.Updates,
        private val log: TaskLogs.Log,
    ) {
        private val tracker = ProgressTracker(preferences.clips.map(VideoClip::seconds))

        // A post with several videos has an announcement for each of them.
        private var announced = 0
        private var begun = 0

        /** What is downloaded, or null if yt-dlp did not get that far. */
        var media: AnnouncedMedia? = null
            private set

        lateinit var output: ProcessOutput
            private set

        suspend fun run() {
            staging.info.delete()
            val item = task.media.item
            // An old answer has nothing in it that a new yt-dlp has learned.
            val asksAgain = item?.isPicked == true || task.wasRepaired
            output = connections.use { connection ->
                val command =
                    arguments.download(
                        url = task.url,
                        item = item,
                        preferences = preferences,
                        connection = connection,
                        staging = staging,
                        known = if (asksAgain) null else knownInfo(task.url),
                    )
                ytDlp.run(command, ::follow)
            }
            // It may have been the very last line.
            readAnnouncement()
        }

        /** Returns false for lines that nobody wants to read afterwards. */
        private fun follow(line: String): Boolean {
            readAnnouncement()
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

        private fun readAnnouncement() {
            if (begun == announced) return
            val media = MediaInfoReader.read(staging.info, announced) ?: return
            begun = announced
            tracker.begin(media)
            if (this.media == null) updates.found(media.whole)
            this.media = media
        }

        fun failed(category: ErrorCategory, message: String): TaskRunner.Result {
            val step = if (media == null) TaskError.Step.LookUp else TaskError.Step.Download
            // ffmpeg often does not say why it failed. A full phone is the most frequent reason.
            val isFull =
                category == ErrorCategory.Unknown &&
                    staging.root.exists() &&
                    staging.root.usableSpace < ALMOST_FULL_BYTES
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

// Some errors begin with \r, which counts as the end of a line. The reason comes after it.
private val INTERRUPTED_ERROR = Regex("ERROR: [\r\n]+")

/** The errors without the warnings, or everything if there is no line marked as an error. */
internal fun ProcessOutput.errorMessage(): String =
    stderr
        .replace(INTERRUPTED_ERROR, "ERROR: ")
        .lines()
        .filter { it.startsWith("ERROR: ") }
        .joinToString("\n") { it.removePrefix("ERROR: ") }
        .ifEmpty { stderr.ifBlank { stdout } }

/** yt-dlp was content, but there is no file. */
private fun ProcessOutput.whyNothingWasDone(): ErrorCategory {
    val isPlaylist = "[download] Downloading playlist: " in stdout
    return when {
        // Some of its videos may be in the archive, but not all of them.
        isPlaylist && "[download] Downloading item " in stdout -> ErrorCategory.Playlist
        "has already been recorded in the archive" in stdout -> ErrorCategory.AlreadyInArchive
        isPlaylist -> ErrorCategory.Playlist
        else -> ErrorCategory.Unknown
    }
}
