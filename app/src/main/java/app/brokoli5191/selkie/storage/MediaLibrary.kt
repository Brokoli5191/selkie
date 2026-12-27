package app.brokoli5191.selkie.storage

import java.io.File

/** Where finished files go. */
interface MediaLibrary {
    /** The place where a new task can collect its files. */
    fun staging(taskId: String, hidden: Boolean): Staging

    /**
     * Deletes what is left of tasks that do not exist any more.
     *
     * @param taskIds is asked only after looking for leftovers. A task that is added in between is
     *   known by then and keeps its files.
     * @return the freed space in bytes
     */
    fun deleteStagingAllBut(taskIds: () -> Set<String>): Long

    /** How many bytes [deleteStagingAllBut] would free. */
    fun sizeOfStagingAllBut(taskIds: () -> Set<String>): Long

    /**
     * Moves the finished files of a task to the folders of the user and tells the other apps. If
     * one of them cannot be saved, all of them stay in [staging] for the next attempt.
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
