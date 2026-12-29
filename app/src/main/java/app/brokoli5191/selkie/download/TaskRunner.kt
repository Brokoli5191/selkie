package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.PostPart
import kotlinx.coroutines.awaitCancellation

/** Does the work of a task. The queue decides when. */
interface TaskRunner {
    /**
     * Works on [task] until it is done or has failed. If the coroutine is canceled, all programs
     * are stopped, and what is there already stays for the next attempt.
     */
    suspend fun run(task: Task, updates: Updates): Result

    /** Deletes everything that belongs to a task except its finished files. */
    suspend fun cleanUp(task: Task)

    interface Updates {
        /**
         * The website has answered, now the download begins. Comes once more if it turns out only
         * then that it is live.
         *
         * @param images the pictures next to a video, or null if nobody has looked for any. The
         *   task keeps them for a restart.
         */
        fun found(info: MediaInfo, images: List<PostPart>? = null)

        fun progress(progress: Progress)

        /**
         * Returns as soon as somebody stops the recording of a live stream. Whoever asks for it has
         * to save what there is, see [LiveRunner].
         */
        suspend fun awaitStop() {
            awaitCancellation()
        }

        /**
         * Everything is downloaded and gets saved after this. Whoever has more files for the task
         * finishes them now, see [LiveRunner].
         */
        suspend fun beforeSaving(log: TaskLogs.Log) = Unit
    }

    sealed interface Result {
        /**
         * @param missing how many parts of a post could not be downloaded
         * @param size of all [files] in bytes. Only [JobRunner] looks at them, and it is null if
         *   nobody can tell.
         */
        data class Completed(
            val files: List<String>,
            val missing: Int = 0,
            val size: Long? = null,
        ) : Result

        data class Failed(val error: TaskError) : Result

        /** Somebody has stopped a recording before there was anything of it. */
        data object Nothing : Result
    }
}
