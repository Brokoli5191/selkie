package app.brokoli5191.selkie.download

import app.brokoli5191.selkie.gallery.PostPart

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
         * The website has answered, now the download begins.
         *
         * @param images the pictures next to a video, or null if nobody has looked for any. The
         *   task keeps them for a restart.
         */
        fun found(info: MediaInfo, images: List<PostPart>? = null)

        fun progress(progress: Progress)
    }

    sealed interface Result {
        /** @param missing how many parts of a post could not be downloaded */
        data class Completed(val files: List<String>, val missing: Int = 0) : Result

        data class Failed(val error: TaskError) : Result
    }
}
