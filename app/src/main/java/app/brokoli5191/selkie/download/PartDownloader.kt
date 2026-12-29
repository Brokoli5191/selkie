package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.GalleryDlErrors
import app.brokoli5191.selkie.gallery.GalleryDl
import app.brokoli5191.selkie.gallery.GalleryDlArguments
import app.brokoli5191.selkie.gallery.GalleryDlMissingException
import app.brokoli5191.selkie.gallery.PostEvent
import app.brokoli5191.selkie.gallery.PostEvents
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.Staging
import java.io.File

/**
 * Downloads the parts of a post with gallery-dl.
 *
 * @param isOnline whether the phone itself has a connection
 */
class PartDownloader(
    private val galleryDl: GalleryDl,
    private val arguments: GalleryDlArguments,
    private val connections: Connections,
    private val isOnline: suspend () -> Boolean,
) {
    /**
     * @param missing how many parts are not there
     * @param error what has to change before the task can end. Null if it can, even if something is
     *   missing.
     */
    class Result(val missing: Int, val error: TaskError? = null)

    /**
     * Downloads those [parts] that are not in [staging] yet.
     *
     * @param areExtras they belong to a video that is there already, and that is worth saving
     *   without any of them
     */
    suspend fun download(
        parts: List<PostPart>,
        names: PostNames,
        staging: Staging,
        log: TaskLogs.Log,
        areExtras: Boolean = false,
        onProgress: (Progress) -> Unit = {},
    ): Result {
        val attempt = Attempt(parts, names, staging, log, areExtras, onProgress)
        try {
            attempt.run()
        } catch (e: GalleryDlMissingException) {
            // Somebody has removed it since the preview was there.
            val error = failed(ErrorCategory.ComponentMissing, e.message.orEmpty())
            return Result(attempt.missing, error.takeUnless { areExtras })
        }
        val error =
            if (attempt.hasFailed()) {
                failed(
                    attempt.category.orFullStorage(staging),
                    attempt.message,
                    attempt.asksForBreak,
                )
            } else null
        return Result(attempt.missing, error)
    }

    private fun failed(
        category: ErrorCategory,
        message: String,
        asksForBreak: Boolean = false,
    ) =
        TaskError.of(
            category,
            message,
            TaskError.Step.Download,
            Tool.GalleryDl,
            asksForBreak = asksForBreak,
        )

    private inner class Attempt(
        private val parts: List<PostPart>,
        names: PostNames,
        private val staging: Staging,
        private val log: TaskLogs.Log,
        private val areExtras: Boolean,
        private val onProgress: (Progress) -> Unit,
    ) {
        private val paths = parts.associateWith(names::pathOf)
        private val finished = findFinished()
        private val finishedBefore = finished.size

        /** Something of the last page was there, so the website did not refuse all of it. */
        private var hasBegun = true
        private var hasEndedWell = true

        /** Why something is missing. */
        var category = ErrorCategory.Unknown
            private set

        var message = ""
            private set

        var asksForBreak = false
            private set

        val missing: Int
            get() = parts.size - finished.size

        suspend fun run() {
            val pages = parts.filterNot(finished::contains).groupBy(PostPart::page)
            for ((page, group) in pages) {
                var attempts = 0
                do {
                    val canGoOn = attempt(page, group.filterNot(finished::contains))
                    attempts++
                } while (canGoOn && attempts < ATTEMPTS)
                // The next page would fail for the same reason.
                if (!finished.containsAll(group) && !hasEndedWell && category in LASTING) break
            }
        }

        /**
         * @return whether another attempt can help right now. gallery-dl has made several of its
         *   own for each file, except for those that it leaves to yt-dlp.
         */
        private suspend fun attempt(page: String, group: List<PostPart>): Boolean {
            val output = download(page, group.sortedBy(PostPart::number))
            if (finished.containsAll(group)) return false
            category = GalleryDlErrors.categoryOf(output.stderr, output.exitCode)
            message = GalleryDlErrors.messageOf(output.stderr)
            asksForBreak = GalleryDlErrors.asksForBreak(output.stderr, output.exitCode)
            return category == ErrorCategory.Network &&
                !asksForBreak &&
                GalleryDlErrors.areOfYtDlp(output.stderr)
        }

        private suspend fun download(page: String, group: List<PostPart>): ProcessOutput {
            hasBegun = false
            hasEndedWell = false
            staging.clearFragments()
            val waiting = ArrayDeque(group)
            var current: PostPart? = null
            val numbers = group.map(PostPart::number)
            return connections.use { connection ->
                val command = arguments.download(page, numbers, staging.parts, connection)
                galleryDl.run(command) { line ->
                    val event = PostEvents.parse(line)
                    when (event) {
                        null -> log.add(line)
                        PostEvent.Begins -> {
                            hasBegun = true
                            hasEndedWell = false
                            current = waiting.removeFirstOrNull()
                        }

                        is PostEvent.Progress -> report(event)
                        is PostEvent.Finished ->
                            hasEndedWell = current?.let { keep(File(event.path), it) } == true

                        PostEvent.Failed -> Unit
                    }
                    event == null
                }
            }
        }

        /** Nothing in [Staging.media] is unfinished, so a restart can rely on it. */
        private fun keep(file: File, part: PostPart): Boolean {
            // If a video fails, gallery-dl may still know other addresses of the picture before it
            // in the post, and takes one of those.
            if (part.type != MediaType.Image && MediaType.ofFile(file.name) == MediaType.Image) {
                log.add("[selkie] ${file.name} is only a picture")
                file.delete()
                return false
            }
            val target = File(staging.media, paths.getValue(part) + "." + file.extension)
            target.parentFile?.mkdirs()
            if (!file.renameTo(target)) {
                log.add("[selkie] Cannot rename ${file.name} to ${target.name}")
                return false
            }
            finished += part
            onProgress(Progress(fraction = finished.size.toFloat() / parts.size))
            return true
        }

        private fun report(progress: PostEvent.Progress) {
            val current = progress.percent.coerceIn(0, 100) / 100f
            onProgress(
                Progress(
                    fraction = ((finished.size + current) / parts.size).coerceAtMost(1f),
                    bytesPerSecond = progress.bytesPerSecond,
                ),
            )
        }

        private fun findFinished(): MutableSet<PostPart> {
            val files =
                staging.media
                    .walk()
                    .filter(File::isFile)
                    .map { it.relativeTo(staging.media).invariantSeparatorsPath }
                    .toList()
            return parts.filterTo(mutableSetOf()) { part ->
                files.any {
                    it.substringBeforeLast('.') == paths[part] && MediaType.ofFile(it) == part.type
                }
            }
        }

        /** False if the files that are there are worth saving, even if some are missing. */
        suspend fun hasFailed(): Boolean {
            if (missing == 0) return false
            if (finished.isEmpty() && !areExtras) return true
            return when (category) {
                ErrorCategory.StorageFull,
                ErrorCategory.FolderProblem -> true

                ErrorCategory.Network -> {
                    // One dead server among several is no reason to give up, and neither is one
                    // that did not answer the second time either. But if a website only needs a
                    // break, the rest of the post is there after that.
                    val isGettingFurther = finished.size > finishedBefore
                    val isWorthIt = isGettingFurther || asksForBreak && !areExtras
                    !hasEndedWell && isWorthIt || !isOnline()
                }

                // The rest is there as soon as the user has signed in or gallery-dl is newer.
                ErrorCategory.LoginRequired,
                ErrorCategory.ExtractorBroken -> !hasBegun && !areExtras

                else -> false
            }
        }
    }

    private companion object {
        const val ATTEMPTS = 3
        val LASTING =
            setOf(
                ErrorCategory.Network,
                ErrorCategory.ProxyRefused,
                ErrorCategory.StorageFull,
                ErrorCategory.FolderProblem,
            )
    }
}
