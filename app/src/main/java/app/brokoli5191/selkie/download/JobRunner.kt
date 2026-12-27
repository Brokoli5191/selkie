package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.gallery.PhotoSites
import app.brokoli5191.selkie.history.SavedMedia
import app.brokoli5191.selkie.media.MediaType

/**
 * Passes every task on to the runner that knows how to do its job. Nobody has looked at some of the
 * links before, and then it shows only during the work that there are pictures behind one, or that
 * the same is on the phone already.
 *
 * @param isBlocked whether Android keeps all of them from a link
 */
class JobRunner(
    private val media: TaskRunner,
    private val posts: PostRunner,
    private val commands: TaskRunner,
    private val logs: TaskLogs,
    private val savedMedia: suspend () -> SavedMedia,
    private val isBlocked: suspend (url: String) -> Boolean = { false },
) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        // Each attempt has a log of its own, no matter how many programs work on it.
        logs.delete(task.id)
        // A command can have several links.
        if (task.url.lines().any { isBlocked(it) }) {
            return TaskRunner.Result.Failed(TaskError.ofLocalNetwork())
        }
        return when (task.job) {
            is Task.Job.Command -> commands.run(task, updates)
            is Task.Job.Post -> posts.run(task, updates)
            is Task.Job.Media ->
                if (task.isUnseen) runUnlessSaved(task, updates) else runMedia(task, updates)
        }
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

    private suspend fun runMedia(task: Task, updates: TaskRunner.Updates): TaskRunner.Result =
        when {
            !task.mayBePost -> media.run(task, updates)
            task.info.parts.isNotEmpty() -> posts.run(task, updates)
            PhotoSites.isPhotoLink(task.ownUrl) ->
                // If there are no pictures after all, yt-dlp may know what it is.
                posts.run(task, updates).orElse { media.run(task, updates) }

            // yt-dlp would take the videos and not say a word about the pictures next to them.
            // Whoever has looked at the post knows about those and did not want them.
            task.info == MediaInfo() &&
                task.wantsPictures &&
                posts.mayFindPicturesBeside(task.ownUrl) ->
                posts.runIfPictures(task, updates) ?: runMediaOrPost(task, updates)

            else -> runMediaOrPost(task, updates)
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
        if (!posts.mayKnowMore(task.ownUrl, error)) return result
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
        override fun found(info: MediaInfo) {
            val isPost = info.isAudioOnly && PhotoSites.hasPicturesWithMusic(task.ownUrl)
            if (isPost && task.wantsPictures) throw PicturesAreMissing()
            updates.found(info)
        }
    }

    private class PicturesAreMissing : Exception()

    /** Stops everything if the files are there already. The exception ends the program here too. */
    private class CopyWatcher(
        private val task: Task,
        private val saved: SavedMedia,
        private val updates: TaskRunner.Updates,
    ) : TaskRunner.Updates by updates {
        override fun found(info: MediaInfo) {
            // The list shall show what it is in any case.
            updates.found(info)
            val type = task.preferences?.type ?: MediaType.Video
            if (saved.has(task.url, info, type)) throw IsSaved()
        }
    }

    private class IsSaved : Exception()
}

/** Whoever wants only the sound does not miss them. */
private val Task.wantsPictures: Boolean
    get() = preferences?.type != MediaType.Audio
