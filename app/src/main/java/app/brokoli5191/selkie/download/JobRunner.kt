package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.PhotoSites
import app.brokoli5191.selkie.media.MediaType

/**
 * Passes every task on to the runner that knows how to do its job. Nobody has looked at some of the
 * links before, and then it shows only during the work that there are pictures behind one.
 */
class JobRunner(
    private val media: TaskRunner,
    private val posts: PostRunner,
    private val commands: TaskRunner,
    private val logs: TaskLogs,
) : TaskRunner {

    override suspend fun run(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
        // Each attempt has a log of its own, no matter how many programs work on it.
        logs.delete(task.id)
        return when (task.job) {
            is Task.Job.Command -> commands.run(task, updates)
            is Task.Job.Post -> posts.run(task, updates)
            is Task.Job.Media ->
                when {
                    !task.mayBePost -> media.run(task, updates)
                    task.info.parts.isNotEmpty() -> posts.run(task, updates)
                    PhotoSites.isPhotoLink(task.ownUrl) ->
                        // If there are no pictures after all, yt-dlp may know what it is.
                        posts.run(task, updates).orElse { media.run(task, updates) }

                    else -> runMedia(task, updates)
                }
        }
    }

    private suspend fun runMedia(task: Task, updates: TaskRunner.Updates): TaskRunner.Result {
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
            val wantsMore = task.preferences?.type != MediaType.Audio
            if (wantsMore && info.isAudioOnly && PhotoSites.hasPicturesWithMusic(task.ownUrl)) {
                throw PicturesAreMissing()
            }
            updates.found(info)
        }
    }

    private class PicturesAreMissing : Exception()
}
