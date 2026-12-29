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
import app.brokoli5191.selkie.storage.files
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
    private val knownInfo:
        (url: String, preferences: DownloadPreferences, isSignedIn: Boolean) -> File?,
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
            suspend fun attempt(plan: Plan, earlierInfo: MediaInfo) =
                retries.askUntilAnswered(
                    outputOf = { it.output.takeIf { _ -> it.media == null } },
                ) {
                    Attempt(task, plan, earlierInfo, staging, updates, log).also { it.run() }
                }
            var attempt = attempt(Plan(preferences), task.info)
            // Nothing can be left out twice, so this comes to an end.
            while (true) {
                val (problem, plan) = attempt.simplerPlan() ?: break
                log.add("[selkie] $problem, trying again without it")
                attempt = attempt(plan, attempt.info ?: attempt.earlierInfo)
            }
            val isAllThere =
                attempt.output.succeeded || attempt.finishesUnknownFile() || attempt.hasLooseParts()
            if (isAllThere) return@use save(attempt)
            attempt.forgetBrokenParts()
            attempt.failed(attempt.category, attempt.output.errorMessage())
        }
    }

    override suspend fun cleanUp(task: Task) {
        library.stagingOf(task).delete()
        logs.delete(task.id)
    }

    private suspend fun save(attempt: Attempt): TaskRunner.Result {
        val images = attempt.downloadImages()
        if (images?.error != null) return TaskRunner.Result.Failed(images.error)
        attempt.beforeSaving()
        val missing = images?.missing ?: 0
        val found = attempt.info ?: attempt.earlierInfo
        // It had an end after all, so it was only a file whose size nobody knew.
        val isWhole = found.isEndless && attempt.staging.recordings.isEmpty()
        val info = if (isWhole) found.copy(isLive = false, isEndless = false) else found
        val result =
            library.deliver(
                attempt.staging,
                info.isSound,
                attempt.preferences,
                attempt.log,
                missing,
                picturesLast = true,
            ) { files ->
                remember(attempt.task, info, files, missing)
            }
        return result ?: attempt.failed(attempt.output.whyNothingWasDone(), attempt.output.stdout)
    }

    /**
     * How an attempt goes about it. What fails here is left out, because the video matters more.
     */
    private data class Plan(
        val preferences: DownloadPreferences,
        val allowsGaps: Boolean = false,
        val useAria2c: Boolean = true,
        val without: Set<OptionalStep> = emptySet(),
    )

    /**
     * One run of yt-dlp.
     *
     * @param earlierInfo what was known before. With an archive, yt-dlp says nothing about what an
     *   earlier attempt has finished.
     */
    private inner class Attempt(
        val task: Task,
        private val plan: Plan,
        val earlierInfo: MediaInfo,
        val staging: Staging,
        private val updates: TaskRunner.Updates,
        val log: TaskLogs.Log,
    ) {
        val preferences = plan.preferences
        private val tracker = ProgressTracker(preferences.clips.map(VideoClip::seconds))
        private val gaps = GapWatcher(plan.allowsGaps)
        private var gap: GapException? = null
        private var needsChoice = false

        /** What yt-dlp has begun and not finished. Whatever is left here in the end has failed. */
        private val openSteps = mutableListOf<ProgressLine.Processing>()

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
            get() =
                if (needsChoice) ErrorCategory.Playlist
                else gap?.category ?: YtDlpErrors.categoryOf(output.stderr, output.stdout)

        private val isLive: Boolean
            get() = media?.info?.isLive == true

        /** Whether there is something of it by now. */
        private var hasBegun = false

        /** The answer to an earlier lookup, if yt-dlp got one. */
        private var known: File? = null

        suspend fun run() {
            staging.info.delete()
            // An old answer has nothing in it that a new yt-dlp has learned, and its links can be
            // too old for the rest of a video. Nor does it know that a live stream is over.
            val asks =
                task.media.item?.isPicked == true ||
                    task.wasRepaired ||
                    plan.allowsGaps ||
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

        /** What has failed, and the plan without it. Null if the video itself is the problem. */
        fun simplerPlan(): Pair<String, Plan>? {
            val failedStep = OptionalStep.entries.find { it !in plan.without && hasFailed(it) }
            return when {
                // Another attempt could write over a recording or take less for the whole stream.
                // LiveRunner keeps what there is.
                output.succeeded || isLive -> null
                preferences.sponsorBlock.isNotEmpty() && SPONSORBLOCK_IS_DOWN in output.stderr ->
                    "SponsorBlock does not answer" to
                        plan.copy(preferences = preferences.copy(sponsorBlock = ""))

                // yt-dlp would have no better connection.
                plan.useAria2c &&
                    ARIA2C_HAS_FAILED in output.stderr &&
                    category == ErrorCategory.Unknown ->
                    "aria2c has failed" to plan.copy(useAria2c = false)

                failedStep != null ->
                    failedStep.failure to plan.copy(without = plan.without + failedStep)

                // The website does not have all of the video, or the links are too old.
                !plan.allowsGaps && gap?.isLack == true ->
                    "The website lacks a part of the video" to plan.copy(allowsGaps = true)

                else -> null
            }
        }

        private fun hasFailed(step: OptionalStep): Boolean {
            val open = openSteps.filter { it.step in step.names }
            if (step != OptionalStep.WriteForIpod) return open.isNotEmpty()
            // The next attempt is only right for .m4a files, and here nothing else can be there.
            return media?.count == 1 &&
                (open.any { it.fileType == "m4a" } || IPOD_REFUSES.containsMatchIn(output.stderr))
        }

        /** @param asks whether the website is asked even if there is an answer from before */
        private suspend fun download(asks: Boolean): ProcessOutput = connections.use { settings ->
            val connection = settings.copy(useAria2c = settings.useAria2c && plan.useAria2c)
            if (!connection.useAria2c) staging.clearAria2c()
            // It is only known that there are pictures. If somebody has seen a video as well, that
            // one is wanted, wherever it is.
            val extractor =
                if (task.info != MediaInfo() || task.media.images.isNullOrEmpty()) null
                else PhotoSites.extractorOfPost(task.url)
            // The answer can be about a page that the post links to.
            known =
                if (asks || extractor != null) null
                else knownInfo(task.url, preferences, connection.cookies != null)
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
                    allowsGaps = plan.allowsGaps,
                    isLive = task.info.isLive,
                    // Afterwards, many websites have the whole stream from its beginning. If a
                    // website has never called it live, it does not do so now.
                    onlyLive = staging.recordings.isNotEmpty() && !task.info.isEndless,
                    without = plan.without,
                )
            try {
                ytDlp.run(command, onLine = ::follow).also { gaps.finish() }
            } catch (e: GapException) {
                log.add(
                    if (isLive) "[selkie] The live stream has broken off"
                    else "[selkie] A part of the video is missing, stopping here",
                )
                gap = e
                // It may even have finished its file before it could be stopped.
                if (e.isSkipped) staging.clear()
                ProcessOutput(exitCode = 1, stderr = e.message.orEmpty())
            } catch (e: BeginsAnew) {
                log.add("[selkie] The recording counts, yt-dlp shall not begin anew")
                ProcessOutput(exitCode = 1, stderr = e.message.orEmpty())
            } catch (e: NeedsChoice) {
                log.add("[selkie] yt-dlp does not know this page, so somebody has to choose first")
                needsChoice = true
                staging.clear()
                ProcessOutput(exitCode = 1, stdout = e.message.orEmpty())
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
            val progress = ProgressParser.parse(line)
            if (progress is ProgressLine.Transfer && media?.isEndless(progress) == true) {
                becomeLive()
            }
            tracker.update(line)?.let {
                hasBegun = true
                updates.progress(it)
            }
            if (progress is ProgressLine.Processing) {
                if (progress.isFinished) openSteps.removeLastOrNull() else openSteps += progress
            }
            if (progress != null) return false
            log.add(line)
            val isPicked = task.media.item?.isPicked == true
            if (!isPicked && SEVERAL_ON_UNKNOWN_PAGE.containsMatchIn(line)) throw NeedsChoice(line)
            if (isLive && hasBegun && line.startsWith(ASKS_AGAIN)) {
                throw BeginsAnew(line.removePrefix(ASKS_AGAIN).substringBeforeLast(ASKS_WHERE))
            }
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
            if (!isFirst) return
            // The first part of it had no end either.
            if (task.info.isEndless && media.hasOpenEnd) becomeLive()
            else info?.let { updates.found(it, task.media.images) }
        }

        /** From now on, everybody knows that somebody has to stop it. */
        private fun becomeLive() {
            media = media?.let { it.copy(info = it.info.copy(isLive = true, isEndless = true)) }
            info?.let { updates.found(it, task.media.images) }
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

        /**
         * Whether yt-dlp has finished all parts of a video and only cannot make one file of them.
         */
        fun hasLooseParts(): Boolean {
            if (openSteps.singleOrNull()?.step != "Concat") return false
            // The names of the parts. yt-dlp leaves them there if ffmpeg fails.
            val list = staging.media.files().find { it.extension == LIST_OF_PARTS }
            if (list == null && DO_NOT_FIT !in output.stderr) return false
            // As soon as there is more space, the next attempt can join them.
            if (category.orFullStorage(staging) == ErrorCategory.StorageFull) return false
            list?.run {
                // What ffmpeg has written so far.
                resolveSibling(nameWithoutExtension).delete()
                delete()
            }
            log.add("[selkie] The parts of the video cannot be joined, saving them one by one")
            return true
        }

        /**
         * yt-dlp takes the files that are there, and what ffmpeg cannot read today it cannot read
         * tomorrow. So if joining or converting has failed, the next attempt gets everything anew,
         * unless it is known that the files are fine. A recording exists only once.
         */
        fun forgetBrokenParts() {
            val isKnown = category.orFullStorage(staging) != ErrorCategory.Unknown
            if (openSteps.isEmpty() || isKnown || isLive || staging.recordings.isNotEmpty()) return
            if (FFMPEG_DID_NOT_END.containsMatchIn(output.stderr)) return
            log.add("[selkie] The files may be broken, the next attempt downloads them anew")
            staging.clearParts()
        }

        /** Returns null if nobody wants any or if there is no video. */
        suspend fun downloadImages(): PartDownloader.Result? {
            val parts = task.media.images?.ifEmpty { null } ?: return null
            val info = info ?: earlierInfo.takeIf { hasMedia() } ?: return null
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
            // YouTube refuses fragments for the same reasons as a whole file.
            val mayBeOutdated =
                gap?.isLack ?: YtDlpErrors.mayBeOutdated(output.stderr, output.stdout)
            val reason = category.orFullStorage(staging)
            if (reason == ErrorCategory.StorageFull) staging.clearHalfFiles()
            return TaskRunner.Result.Failed(
                TaskError.of(
                    reason,
                    message,
                    step,
                    mayBeOutdated = mayBeOutdated,
                    asksForBreak = YtDlpErrors.asksForBreak(output.stderr),
                ),
            )
        }
    }

    private companion object {
        const val ANNOUNCEMENT = """[info] Writing '{"info":"""
        const val SPONSORBLOCK_IS_DOWN = "Unable to communicate with SponsorBlock API"
        const val ARIA2C_HAS_FAILED = "ERROR: aria2c exited with code "
        const val DO_NOT_FIT = "different streams/codecs and cannot be concatenated"
        const val LIST_OF_PARTS = "concat"

        // Around the error, which can be about anything.
        const val ASKS_AGAIN = "WARNING: The info failed to download: "
        const val ASKS_WHERE = "; trying with URL "

        // Comes before the first of them.
        val SEVERAL_ON_UNKNOWN_PAGE = Regex("""^\[generic] Playlist .*: Downloading \d+ items""")

        // It is missing, or Android has ended it, and then its last words are not about an error.
        val FFMPEG_DID_NOT_END =
            Regex("""ERROR: \w+: +(Stream #|frame=|size=)|Press \[q]|ffmpeg not found""")

        // Only ffmpeg as a downloader says it like this, for example for a clip.
        val IPOD_REFUSES = Regex("""\[ipod @ .*codec not currently supported in container""")
    }
}

/**
 * The links in an earlier answer can have died, so yt-dlp asks the website again whatever has
 * failed, even if it was only the cover. It would download what the website has left of a live
 * stream, and that would take the place of the recording.
 */
private class BeginsAnew(error: String) : Exception(error)

/**
 * There are several videos on a page that yt-dlp does not know. They can be about anything, such as
 * advertisements or the news of the day, and nobody has asked for all of them.
 */
private class NeedsChoice(line: String) : Exception(line)

private val Task.media: Task.Job.Media
    get() = job as Task.Job.Media

// Some errors begin with \r, which counts as the end of a line. The reason comes after it.
private val INTERRUPTED_ERROR = Regex("ERROR: [\r\n]+")

/** The lines that are marked as errors, or everything if there is none. */
internal fun ProcessOutput.errorMessage(): String =
    stderr
        .replace(INTERRUPTED_ERROR, "ERROR: ")
        .lines()
        .filter { it.startsWith("ERROR: ") }
        .joinToString("\n")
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
