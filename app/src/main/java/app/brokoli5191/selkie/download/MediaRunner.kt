package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.YtDlp
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.YtDlpErrors
import app.brokoli5191.selkie.gallery.PhotoSites
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.StagedFile
import app.brokoli5191.selkie.storage.Staging
import java.io.File
import java.io.IOException

/** Downloads videos and music with yt-dlp, and the pictures next to them with gallery-dl. */
class MediaRunner(
    private val ytDlp: YtDlp,
    private val arguments: YtDlpArguments,
    private val connections: Connections,
    private val retries: LookupRetries,
    private val images: PartDownloader,
    private val library: MediaLibrary,
    private val logs: TaskLogs,
    private val knownInfo: (url: String, isSignedIn: Boolean) -> File?,
    private val remember: Remember,
) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        val preferences =
            // Some websites have only sound, and that shall get a cover and tags like all music.
            if (task.info.isSound) task.media.preferences.copy(type = MediaType.Audio)
            else task.media.preferences
        val staging = library.staging(task.id, preferences.hiddenFolder)
        try {
            staging.create()
        } catch (e: IOException) {
            return cannotSave(e)
        }
        return logs.open(task.id).use { log ->
            suspend fun attempt(preferences: DownloadPreferences, allowsGaps: Boolean = false) =
                retries.askUntilAnswered(
                    outputOf = { it.output.takeIf { _ -> it.media == null } },
                ) {
                    Attempt(task, preferences, allowsGaps, staging, updates, log).also { it.run() }
                }
            var attempt = attempt(preferences)
            if (!attempt.output.succeeded && SPONSORBLOCK_IS_DOWN in attempt.output.stderr) {
                // Better a video with its advertising than none at all.
                log.add("[selkie] SponsorBlock does not answer, trying again without it")
                attempt = attempt(preferences.copy(sponsorBlock = ""))
            }
            if (attempt.lacksFragment) {
                log.add("[selkie] The website lacks a part of the video, trying again without it")
                attempt = attempt(attempt.preferences, allowsGaps = true)
            }
            if (attempt.output.succeeded || attempt.finishesUnknownFile()) save(attempt)
            else attempt.failed(attempt.category, attempt.output.errorMessage())
        }
    }

    override suspend fun cleanUp(task: Task) {
        library.staging(task.id, task.preferences?.hiddenFolder == true).delete()
        logs.delete(task.id)
    }

    private suspend fun save(attempt: Attempt): TaskRunner.Result {
        val images = attempt.downloadImages()
        if (images?.error != null) return TaskRunner.Result.Failed(images.error)
        attempt.beforeSaving()
        val missing = images?.missing ?: 0
        val info = attempt.info ?: attempt.task.info
        val result =
            library.deliver(
                attempt.staging,
                info.isSound,
                attempt.preferences,
                missing,
                picturesLast = true,
            ) { files ->
                remember(attempt.task, info, files, missing)
            }
        return result ?: attempt.failed(attempt.output.whyNothingWasDone(), attempt.output.stdout)
    }

    /** One run of yt-dlp. */
    private inner class Attempt(
        val task: Task,
        val preferences: DownloadPreferences,
        private val allowsGaps: Boolean,
        val staging: Staging,
        private val updates: TaskRunner.Updates,
        private val log: TaskLogs.Log,
    ) {
        private val tracker = ProgressTracker(preferences.clips.map(VideoClip::seconds))
        private val gaps = GapWatcher(allowsGaps)
        private var gap: GapException? = null

        // A post with several videos has an announcement for each of them.
        private var announced = 0
        private var begun = 0

        /** What yt-dlp is downloading, or null if it did not get that far. */
        var media: AnnouncedMedia? = null
            private set

        /** Everything that is downloaded, including the pictures next to the video. */
        val info: MediaInfo?
            get() = media?.whole?.cutTo(preferences.clips)?.withImages(task.media.images.orEmpty())

        lateinit var output: ProcessOutput
            private set

        /** Why there is no video. */
        val category: ErrorCategory
            get() = gap?.category ?: YtDlpErrors.categoryOf(output.stderr, output.stdout)

        private val isLive: Boolean
            get() = media?.info?.isLive == true

        /** Whether the website does not have all of the video, or the links are too old. */
        val lacksFragment: Boolean
            get() = gap?.isLack == true

        /** The answer to an earlier lookup, if yt-dlp got one. */
        private var known: File? = null

        suspend fun run() {
            staging.info.delete()
            // An old answer has nothing in it that a new yt-dlp has learned, and its links can be
            // too old for the rest of a video. Nor does it know that a live stream is over.
            val asks =
                task.media.item?.isPicked == true ||
                    task.wasRepaired ||
                    allowsGaps ||
                    task.recording != null
            output = download(asks)
            // Signing out deletes the answers, and so does Android when it needs the space.
            if (!output.succeeded && announced == 0 && known?.exists() == false) {
                log.add("[selkie] The earlier answer is gone, asking the website again")
                output = download(asks = true)
            }
            // It may have been the very last line.
            readAnnouncement()
        }

        /** @param asks whether the website is asked even if there is an answer from before */
        private suspend fun download(asks: Boolean): ProcessOutput = connections.use { connection ->
            if (!connection.useAria2c) staging.clearAria2c()
            // It is only known that there are pictures. If somebody has seen a video as well, that
            // one is wanted, wherever it is.
            val extractor =
                if (task.info != MediaInfo() || task.media.images.isNullOrEmpty()) null
                else PhotoSites.extractorOfPost(task.url)
            // The answer can be about a page that the post links to.
            known =
                if (asks || extractor != null) null
                else knownInfo(task.url, connection.cookies != null)
            val command =
                arguments.download(
                    url = task.url,
                    item = task.media.item,
                    preferences = preferences,
                    connection = connection,
                    staging = staging,
                    known = known,
                    extractor = extractor,
                    postNumber = extractor?.let { PhotoSites.numberOfPost(task.url) },
                    allowsGaps = allowsGaps,
                    isLive = task.info.isLive,
                    // Afterwards, many websites have the whole stream from its beginning.
                    onlyLive = staging.recordings.isNotEmpty(),
                )
            try {
                ytDlp.run(command, ::follow).also { gaps.finish() }
            } catch (e: GapException) {
                log.add(
                    if (isLive) "[selkie] The live stream has broken off"
                    else "[selkie] A part of the video is missing, stopping here",
                )
                gap = e
                // It may even have finished its file before it could be stopped.
                if (e.isSkipped) staging.clear()
                ProcessOutput(exitCode = 1, stderr = e.message.orEmpty())
            }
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
            if (isLive) gaps.followLive(line) else gaps.follow(line)
            return true
        }

        private fun readAnnouncement() {
            if (begun == announced) return
            val media = MediaInfoReader.read(staging.info, announced) ?: return
            begun = announced
            tracker.begin(media)
            val isFirst = this.media == null
            this.media = media
            if (isFirst) info?.let { updates.found(it, task.media.images) }
        }

        /** Whether yt-dlp has only failed because nobody told it what the file is. */
        fun finishesUnknownFile(): Boolean {
            // The first of several files is not all of them, and whoever wants music does not want
            // a picture.
            if (preferences.type != MediaType.Video || media?.count != 1) return false
            val ending = staging.finishUnknownFile() ?: return false
            log.add("[selkie] Nobody says what the file is, but its content does: $ending")
            return true
        }

        /** Returns null if nobody wants any or if there is no video. */
        suspend fun downloadImages(): PartDownloader.Result? {
            val parts = task.media.images?.ifEmpty { null } ?: return null
            // With an archive, yt-dlp says nothing about what an earlier attempt has finished.
            val info = info ?: task.info.takeIf { hasMedia() } ?: return null
            // The bar has been full once, and it would have to begin again.
            updates.progress(Progress())
            val result =
                images.download(
                    parts,
                    PostNames(info, preferences),
                    staging,
                    log,
                    areExtras = true,
                )
            if (result.error == null) updates.progress(Progress(Progress.Stage.Processing))
            return result
        }

        private fun hasMedia(): Boolean =
            StagedFile.listOf(staging, audioOnly = false).any {
                it.isMedium && it.type != MediaType.Image
            }

        suspend fun beforeSaving() = updates.beforeSaving(log)

        fun failed(category: ErrorCategory, message: String): TaskRunner.Result {
            val step = if (media == null) TaskError.Step.LookUp else TaskError.Step.Download
            return TaskRunner.Result.Failed(
                TaskError.of(category.orFullStorage(staging), message, step),
            )
        }
    }

    private companion object {
        const val ANNOUNCEMENT = """[info] Writing '{"info":"""
        const val SPONSORBLOCK_IS_DOWN = "Unable to communicate with SponsorBlock API"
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

/** Whether yt-dlp has left out something that was downloaded before. */
internal val ProcessOutput.saysIsInArchive: Boolean
    get() = "has already been recorded in the archive" in stdout

private val FOUND_NOTHING =
    Regex("^WARNING: Extractor \\S+ returned nothing", RegexOption.MULTILINE)
private val NO_ITEMS = Regex(": Downloading 0 items$", RegexOption.MULTILINE)
private val IN_OTHER_POST =
    Regex(" does not pass filter \\(display_id=\\d+\\), skipping \\.\\.$", RegexOption.MULTILINE)
private val IS_OVER =
    Regex(" does not pass filter \\(is_live\\), skipping \\.\\.$", RegexOption.MULTILINE)

/** yt-dlp was content, but there is no file. */
private fun ProcessOutput.whyNothingWasDone(): ErrorCategory {
    val isPlaylist = "[download] Downloading playlist: " in stdout
    return when {
        // For example a story on Instagram that is a picture, or all stories of somebody if none of
        // them is a video.
        FOUND_NOTHING.containsMatchIn(stderr) || NO_ITEMS.containsMatchIn(stdout) ->
            ErrorCategory.NoVideoInPost

        // There was one, but in a post that this one only links to.
        IN_OTHER_POST.containsMatchIn(stdout) -> ErrorCategory.NoVideoInPost

        IS_OVER.containsMatchIn(stdout) -> ErrorCategory.Unavailable

        // Some of its videos may be in the archive, but not all of them.
        isPlaylist && "[download] Downloading item " in stdout -> ErrorCategory.Playlist
        saysIsInArchive -> ErrorCategory.AlreadyInArchive
        isPlaylist -> ErrorCategory.Playlist
        else -> ErrorCategory.Unknown
    }
}
