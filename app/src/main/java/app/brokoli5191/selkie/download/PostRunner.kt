package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PostLookup
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.media.MediaType
import app.brokoli5191.selkie.storage.MediaLibrary
import java.io.IOException

/** Works on posts with pictures, videos and songs. */
class PostRunner(
    private val lookup: PostLookup,
    private val downloader: PartDownloader,
    private val library: MediaLibrary,
    private val logs: TaskLogs,
    private val remember: Remember,
) {
    /**
     * Works on a task like every [TaskRunner].
     *
     * @param takesOver yt-dlp has tried it before, and nobody needs what it has downloaded
     * @param known what is in the post, if somebody has looked already
     */
    suspend fun run(
        task: Task,
        updates: TaskRunner.Updates,
        takesOver: Boolean = false,
        known: Found? = null,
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
                when (val answer = known ?: find(task, log)) {
                    is Found -> answer
                    is Failed -> return TaskRunner.Result.Failed(answer.error)
                }
            val info = found.copy(title = preferences.title.ifEmpty { found.title })
            updates.found(info)
            val names = PostNames(info, preferences)
            val result =
                downloader.download(parts, names, staging, log, onProgress = updates::progress)
            if (result.error != null) return TaskRunner.Result.Failed(result.error)
            updates.progress(Progress(Progress.Stage.Processing))
            library.deliver(staging, audioOnly = false, preferences, log, result.missing) { files ->
                remember(task, info, files, result.missing)
            } ?: error("The files of ${task.id} are gone")
        }
    }

    fun mayKnowMore(url: String, error: TaskError): Boolean = lookup.mayKnowMore(url, error)

    fun mayFindPicturesBeside(url: String): Boolean = lookup.mayFindPicturesBeside(url)

    private sealed interface Answer

    /** What is in a post, as far as somebody wants it. */
    data class Found(val info: MediaInfo, val parts: List<PostPart>) : Answer

    private class Failed(val error: TaskError) : Answer

    /** What is behind the link of a task, or null if nobody can tell. */
    suspend fun find(task: Task): Found? = logs.open(task.id).use { find(task, it) } as? Found

    private suspend fun find(task: Task, log: TaskLogs.Log): Answer {
        (task.job as? Task.Job.Post)?.let {
            return Found(task.info, it.parts)
        }
        val post =
            when (val answer = lookup.lookUp(task.ownUrl, onLine = log::add)) {
                is PostLookup.Result.Found -> answer.post
                is PostLookup.Result.Failed -> return Failed(answer.error)
                PostLookup.Result.Nothing -> return nothing("gallery-dl has found nothing.")
            }
        val parts =
            if (task.preferences?.type != MediaType.Audio) post.parts
            else post.parts.filter { it.type == MediaType.Audio }
        if (parts.isEmpty()) return nothing("There is no sound in this post.")
        return Found(post.toMediaInfo(parts), parts)
    }

    private fun nothing(message: String) =
        Failed(
            TaskError.of(
                ErrorCategory.NoVideoInPost,
                message,
                TaskError.Step.LookUp,
                Tool.GalleryDl,
            ),
        )
}
