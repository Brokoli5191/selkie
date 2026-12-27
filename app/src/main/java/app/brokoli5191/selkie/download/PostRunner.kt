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
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.MediaLibrary
import app.brokoli5191.selkie.storage.Staging
import java.io.File
import java.io.IOException

/**
 * Downloads the pictures, videos and songs of a post with gallery-dl.
 *
 * @param isOnline whether the phone itself has a connection
 */
class PostRunner(
    private val galleryDl: GalleryDl,
    private val arguments: GalleryDlArguments,
    private val lookup: PostLookup,
    private val connections: Connections,
    private val library: MediaLibrary,
    private val logs: TaskLogs,
    private val isOnline: suspend () -> Boolean,
    private val remember: Remember,
) {
    /**
     * Works on a task like every [TaskRunner].
     *
     * @param takesOver yt-dlp has tried it before, and nobody needs what it has downloaded
     */
    suspend fun run(
        task: Task,
        updates: TaskRunner.Updates,
        takesOver: Boolean = false,
    ): TaskRunner.Result = work(task, updates, takesOver) { find(task, it) }

    /**
     * Does the same, but only for a post that has pictures.
     *
     * @return null if it has none or if nobody can tell, and then nothing has happened
     */
    suspend fun runIfPictures(task: Task, updates: TaskRunner.Updates): TaskRunner.Result? {
        val answer = logs.open(task.id).use { find(task, it) } as? Answer.Found ?: return null
        if (answer.parts.none { it.type == MediaType.Image }) return null
        return work(task, updates, takesOver = false) { answer }
    }

    private suspend fun work(
        task: Task,
        updates: TaskRunner.Updates,
        takesOver: Boolean,
        find: suspend (TaskLogs.Log) -> Answer,
    ): TaskRunner.Result {
        val preferences = task.preferences ?: DownloadPreferences()
        val staging = library.staging(task.id, preferences.hiddenFolder)
        if (takesOver) staging.delete()
        try {
            staging.create()
        } catch (e: IOException) {
            return cannotSave(e)
        }
        return logs.open(task.id).use { log ->
            val (found, parts) =
                when (val answer = find(log)) {
                    is Answer.Found -> answer
                    is Answer.Failed -> return TaskRunner.Result.Failed(answer.error)
                }
            val info = found.copy(title = preferences.title.ifEmpty { found.title })
            updates.found(info)
            val attempt = Attempt(parts, PostNames(info, preferences), staging, updates, log)
            try {
                attempt.run()
            } catch (e: GalleryDlMissingException) {
                // Somebody has removed it since the preview was there.
                return failed(ErrorCategory.ComponentMissing, e.message.orEmpty())
            }
            if (attempt.hasFailed()) {
                return failed(attempt.category.orFullStorage(staging), attempt.message)
            }
            updates.progress(Progress(Progress.Stage.Processing))
            library.deliver(staging, audioOnly = false, preferences, attempt.missing) { files ->
                remember(task, info, files, attempt.missing)
            } ?: error("The files of ${task.id} are gone")
        }
    }

    private fun failed(category: ErrorCategory, message: String) =
        TaskRunner.Result.Failed(
            TaskError.of(category, message, TaskError.Step.Download, Tool.GalleryDl),
        )

    fun mayKnowMore(url: String, error: TaskError): Boolean = lookup.mayKnowMore(url, error)

    fun mayFindPicturesBeside(url: String): Boolean = lookup.mayFindPicturesBeside(url)

    private sealed interface Answer {
        data class Found(val info: MediaInfo, val parts: List<PostPart>) : Answer

        class Failed(val error: TaskError) : Answer
    }

    private suspend fun find(task: Task, log: TaskLogs.Log): Answer {
        (task.job as? Task.Job.Post)?.let {
            return Answer.Found(task.info, it.parts)
        }
        val post =
            when (val answer = lookup.lookUp(task.ownUrl, onLine = log::add)) {
                is PostLookup.Result.Found -> answer.post
                is PostLookup.Result.Failed -> return Answer.Failed(answer.error)
                PostLookup.Result.Nothing -> return nothing("gallery-dl has found nothing.")
            }
        val parts =
            if (task.preferences?.type != MediaType.Audio) post.parts
            else post.parts.filter { it.type == MediaType.Audio }
        if (parts.isEmpty()) return nothing("There is no sound in this post.")
        return Answer.Found(post.toMediaInfo(parts), parts)
    }

    private fun nothing(message: String) =
        Answer.Failed(
            TaskError.of(
                ErrorCategory.NoVideoInPost,
                message,
                TaskError.Step.LookUp,
                Tool.GalleryDl,
            ),
        )

    /** Downloads what is not there yet. */
    private inner class Attempt(
        private val parts: List<PostPart>,
        names: PostNames,
        private val staging: Staging,
        private val updates: TaskRunner.Updates,
        private val log: TaskLogs.Log,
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

        val missing: Int
            get() = parts.size - finished.size

        suspend fun run() {
            val pages = parts.filterNot(finished::contains).groupBy(PostPart::page)
            for ((page, group) in pages) {
                val output = download(page, group.sortedBy(PostPart::number))
                if (finished.containsAll(group)) continue
                category = GalleryDlErrors.categoryOf(output.stderr, output.exitCode)
                message = GalleryDlErrors.messageOf(output.stderr)
                // The next page would fail for the same reason.
                if (!hasEndedWell && category in LASTING) break
            }
        }

        private suspend fun download(page: String, group: List<PostPart>): ProcessOutput {
            hasBegun = false
            hasEndedWell = false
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
            val target = File(staging.media, paths.getValue(part) + "." + file.extension)
            target.parentFile?.mkdirs()
            if (!file.renameTo(target)) {
                log.add("[selkie] Cannot rename ${file.name} to ${target.name}")
                return false
            }
            finished += part
            updates.progress(Progress(fraction = finished.size.toFloat() / parts.size))
            return true
        }

        private fun report(progress: PostEvent.Progress) {
            val current = progress.percent.coerceIn(0, 100) / 100f
            updates.progress(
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
            if (finished.isEmpty()) return true
            return when (category) {
                ErrorCategory.StorageFull,
                ErrorCategory.FolderProblem -> true

                ErrorCategory.Network -> {
                    // One dead server among several is no reason to give up, and neither is one
                    // that did not answer the second time either.
                    val isGettingFurther = finished.size > finishedBefore
                    !hasEndedWell && isGettingFurther || !isOnline()
                }

                // The rest is there as soon as the user has signed in or gallery-dl is newer.
                ErrorCategory.LoginRequired,
                ErrorCategory.ExtractorBroken -> !hasBegun

                else -> false
            }
        }
    }

    private companion object {
        val LASTING =
            setOf(ErrorCategory.Network, ErrorCategory.StorageFull, ErrorCategory.FolderProblem)
    }
}
