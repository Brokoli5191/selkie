package app.brokoli5191.selkie.download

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
        /** The website has answered, now the download begins. */
        fun found(info: MediaInfo)

        fun progress(progress: Progress)
    }

    sealed interface Result {
        data class Completed(val files: List<String>) : Result

        data class Failed(val error: TaskError) : Result
    }
}
