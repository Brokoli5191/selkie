package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PhotoSites
import app.brokoli5191.selkie.gallery.PostPart
import app.brokoli5191.selkie.history.SavedMedia
import app.brokoli5191.selkie.media.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Passes every task on to the runner that knows how to do its job. Nobody has looked at some of the
 * links before, and then it shows only during the work that there are pictures behind one, or that
 * the same is on the phone already.
 *
 * @param sizeOf how many bytes a finished file has, or 0 if nobody can tell
 * @param isBlocked whether Android keeps all of them from a link
 * @param isProxyOut whether nobody gets anywhere because the proxy does not answer
 */
class JobRunner(
    private val media: TaskRunner,
    private val posts: PostRunner,
    private val commands: TaskRunner,
    private val logs: TaskLogs,
    private val savedMedia: suspend () -> SavedMedia,
    private val sizeOf: (file: String) -> Long,
    private val isBlocked: suspend (url: String) -> Boolean = { false },
    private val isProxyOut: suspend () -> Boolean = { false },
) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        // Each attempt has a log of its own, no matter how many programs work on it.
        logs.delete(task.id)
        // A command can have several links.
        if (task.url.lines().any { isBlocked(it) }) {
            return TaskRunner.Result.Failed(TaskError.ofLocalNetwork())
        }
        val result =
            when (task.job) {
                is Task.Job.Command -> commands.run(task, updates)
                is Task.Job.Post -> posts.run(task, updates)
                is Task.Job.Media ->
                    if (task.isUnseen) runUnlessSaved(task, updates) else runMedia(task, updates)
            }
        return when (result) {
            is TaskRunner.Result.Completed -> result.measured()
            is TaskRunner.Result.Failed ->
                TaskRunner.Result.Failed(result.error.orOfProxy(isProxyOut))

            else -> result
        }
    }

    /** What yt-dlp says about the size is often only an estimate, and a command says nothing. */
    private suspend fun TaskRunner.Result.Completed.measured(): TaskRunner.Result =
        // If the task is canceled now, it is too late: its files are where they belong.
        withContext(NonCancellable) {
            val size = withContext(Dispatchers.IO) { files.sumOf(sizeOf) }
            copy(size = size.takeIf { it > 0 })
        }

    /** Two links can lead to the same, and that shows only when the website has answered. */
    private suspend fun runUnlessSaved(
        task: Task,
        updates: TaskRunner.Updates,
    ): TaskRunner.Result =
        try {
            runMedia(task, CopyWatcher(task, savedMedia(), updates))
        } catch (_: IsSaved) {
            TaskRunner.Result.Failed(
                TaskError(
                    category = ErrorCategory.AlreadySaved,
                    message = "It is in the history, and its files are still there.",
                    step = TaskError.Step.Download,
                ),
            )
        }

    private suspend fun runMedia(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        val images = (task.job as Task.Job.Media).images
        return when {
            task.info.isLive || !task.mayBePost || !images.isNullOrEmpty() ->
                media.run(task, updates)

            task.info.parts.isNotEmpty() -> posts.run(task, updates)
            PhotoSites.isPhotoLink(task.ownUrl) ->
                // If there are no pictures after all, yt-dlp may know what it is.
                posts.run(task, updates).orElse { media.run(task, updates) }

            images == null && task.wantsPictures && posts.mayFindPicturesBeside(task.ownUrl) ->
                runWithPictures(task, updates)

            else -> runMediaOrPost(task, updates)
        }
    }

    /**
     * For a post that can have videos and pictures. yt-dlp would take the videos and not say a word
     * about the pictures, so gallery-dl is asked first. That does not know every video.
     */
    private suspend fun runWithPictures(
        task: Task,
        updates: TaskRunner.Updates,
    ): TaskRunner.Result {
        val post = posts.find(task) ?: return runMediaOrPost(task, updates)
        val images = post.parts.filter { it.type == MediaType.Image }
        if (images.isEmpty()) return runMediaOrPost(task.with(images), updates)
        val hasEveryVideo =
            post.parts.any { it.type == MediaType.Video } || PhotoSites.showsEveryVideo(task.ownUrl)
        // Somebody who has seen the video has chosen how yt-dlp shall download it.
        if (hasEveryVideo && !task.hasVideo) return posts.run(task, updates, known = post)
        val beside = post.parts.picturesBesideVideo(task.ownUrl)
        val result = media.run(task.with(beside), updates)
        val error = (result as? TaskRunner.Result.Failed)?.error ?: return result
        val hasOnlyPictures =
            task.mayHaveNoVideo(error) &&
                if (beside.isEmpty()) posts.mayKnowMore(task.ownUrl, error)
                else error.mayMeanNoVideo
        return if (hasOnlyPictures) posts.run(task, updates, takesOver = true, known = post)
        else result
    }

    /** @param images the pictures next to its video */
    private fun Task.with(images: List<PostPart>): Task =
        copy(job = (job as Task.Job.Media).copy(images = images.withoutPreviews()))

    /** Somebody has seen that there is a video, or an earlier attempt has found it. */
    private val Task.hasVideo: Boolean
        get() = info != MediaInfo() && (job as Task.Job.Media).item == null

    /** Whoever has seen a video wants to know why it is missing, unless there is none any more. */
    private fun Task.mayHaveNoVideo(error: TaskError): Boolean =
        !hasVideo || error.category == ErrorCategory.NoVideoInPost

    /**
     * Whether yt-dlp can have failed because there are only pictures. Not every website has a clear
     * message for that, and then it is better to have the pictures than nothing.
     */
    private val TaskError.mayMeanNoVideo: Boolean
        get() =
            step == TaskError.Step.LookUp &&
                when (category) {
                    ErrorCategory.NoVideoInPost,
                    ErrorCategory.UnsupportedSite,
                    ErrorCategory.FormatUnavailable,
                    ErrorCategory.LoginRequired,
                    ErrorCategory.Unavailable,
                    ErrorCategory.ExtractorBroken,
                    ErrorCategory.BrowserOnly,
                    ErrorCategory.Unknown -> true

                    // The post shows something from another website, which has its own rules.
                    ErrorCategory.Drm,
                    ErrorCategory.GeoBlocked,
                    ErrorCategory.Playlist -> true

                    // Another post has shown the same video before, but the pictures are new.
                    ErrorCategory.AlreadyInArchive -> true

                    else -> false
                }

    private suspend fun runMediaOrPost(
        task: Task,
        updates: TaskRunner.Updates,
    ): TaskRunner.Result {
        val result =
            try {
                media.run(task, MusicWatcher(task, updates))
            } catch (_: PicturesAreMissing) {
                return posts.run(task, updates, takesOver = true)
            }
        val error = (result as? TaskRunner.Result.Failed)?.error ?: return result
        if (!task.mayHaveNoVideo(error) || !posts.mayKnowMore(task.ownUrl, error)) return result
        // Nobody has chosen anything from the profile, and nobody shall get all of it by accident.
        if (PhotoSites.isProfileOnTikTok(task.ownUrl)) return result
        return posts.run(task, updates, takesOver = true).orElse { result }
    }

    /** @param other is asked if this is an error that leaves something open */
    private suspend fun TaskRunner.Result.orElse(
        other: suspend () -> TaskRunner.Result,
    ): TaskRunner.Result {
        if (this !is TaskRunner.Result.Failed || error.isCertain) return this
        val second = other()
        return if (second is TaskRunner.Result.Failed) {
            TaskRunner.Result.Failed(moreTelling(second.error, error))
        } else second
    }

    override suspend fun cleanUp(task: Task) =
        when (task.job) {
            is Task.Job.Command -> commands.cleanUp(task)
            is Task.Job.Post,
            is Task.Job.Media -> media.cleanUp(task)
        }

    /** The sheet did not know what is behind the link, so it could not say that it is there. */
    private val Task.isUnseen: Boolean
        get() {
            val job = job as? Task.Job.Media ?: return false
            return info.streams.isEmpty() &&
                info.parts.isEmpty() &&
                job.item == null &&
                !job.preferences.again
        }

    /** False if somebody has seen that there is a video, and has chosen one of its formats. */
    private val Task.mayBePost: Boolean
        get() = ownUrl.isNotEmpty() && preferences?.formatId.isNullOrEmpty()

    /**
     * Stops yt-dlp if it has found only the music of a post that has pictures too.
     *
     * An exception ends the program right away, so the music is not saved in the meantime.
     */
    private class MusicWatcher(private val task: Task, private val updates: TaskRunner.Updates) :
        TaskRunner.Updates by updates {
        override fun found(info: MediaInfo, images: List<PostPart>?) {
            val isPost = info.isAudioOnly && PhotoSites.hasPicturesWithMusic(task.ownUrl)
            if (isPost && task.wantsPictures) throw PicturesAreMissing()
            updates.found(info, images)
        }
    }

    private class PicturesAreMissing : Exception()

    /** Stops everything if the files are there already. The exception ends the program here too. */
    private class CopyWatcher(
        private val task: Task,
        private val saved: SavedMedia,
        private val updates: TaskRunner.Updates,
    ) : TaskRunner.Updates by updates {
        override fun found(info: MediaInfo, images: List<PostPart>?) {
            // The list shall show what it is in any case.
            updates.found(info, images)
            val type = task.preferences?.type ?: MediaType.Video
            // Many posts can show the same video, and each has pictures of its own. Its ID says
            // nothing about them.
            val post = if (images.isNullOrEmpty()) info else info.copy(id = "")
            if (saved.has(task.url, post, type)) throw IsSaved()
        }
    }

    private class IsSaved : Exception()
}

/** Whoever wants only the sound does not miss them. */
private val Task.wantsPictures: Boolean
    get() = preferences?.type != MediaType.Audio
