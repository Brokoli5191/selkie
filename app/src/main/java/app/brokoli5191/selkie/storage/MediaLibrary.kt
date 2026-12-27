package app.brokoli5191.selkie.storage

import java.io.File

/** Where finished files go. */
interface MediaLibrary {
    /** The place where a new task can collect its files. */
    fun staging(taskId: String, hidden: Boolean): Staging

    /** Deletes what is left of tasks that do not exist any more. Returns the number of files. */
    fun deleteStagingAllBut(taskIds: Set<String>): Int

    /**
     * Moves the finished files of a task to the folders of the user and tells the other apps.
     *
     * @param audioOnly the files have no picture, whatever their names say
     * @param hidden puts them where the other apps do not find them
     * @return paths or content URIs of the videos, songs and pictures, without those that only
     *   accompany them
     */
    suspend fun publish(staging: Staging, audioOnly: Boolean, hidden: Boolean): List<String>

    /** Tells the other apps about files that are in their place already. */
    suspend fun announce(files: List<File>)
}
